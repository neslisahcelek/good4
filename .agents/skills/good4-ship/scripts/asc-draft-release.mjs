#!/usr/bin/env node
import { createSign } from "node:crypto";
import { appendFileSync, existsSync, readFileSync } from "node:fs";
import { resolve, dirname } from "node:path";
import { fileURLToPath } from "node:url";

const __dirname = dirname(fileURLToPath(import.meta.url));
const repoRoot = resolve(__dirname, "../../../..");

const args = process.argv.slice(2);
const dryRun = args.includes("--dry-run");
const statusOnly = args.includes("--status-only");
const attachBuild = args.includes("--attach-build");

const BUNDLE_ID = process.env.ASC_BUNDLE_ID || "com.good4.iosApp";
const ASC_API_BASE = "https://api.appstoreconnect.apple.com/v1";

function base64Url(input) {
  const buf = Buffer.isBuffer(input) ? input : Buffer.from(input, "utf8");
  return buf.toString("base64").replace(/=/g, "").replace(/\+/g, "-").replace(/\//g, "_");
}

function readMarketingVersion() {
  const pbxprojPath = resolve(repoRoot, "iosApp/iosApp.xcodeproj/project.pbxproj");
  const content = readFileSync(pbxprojPath, "utf8");
  const matches = [...content.matchAll(/MARKETING_VERSION\s*=\s*(\d+\.\d+\.\d+);/g)];
  const unique = new Set(matches.map((m) => m[1]));
  if (unique.size !== 1) {
    throw new Error(
      `Expected consistent MARKETING_VERSION in project.pbxproj, found: ${[...unique].join(", ") || "none"}`
    );
  }
  return [...unique][0];
}

function readReleaseNotes() {
  const notes = {};
  const trPath = resolve(repoRoot, "distribution/ios/whatsnew-tr.txt");
  const enPath = resolve(repoRoot, "distribution/ios/whatsnew-en-US.txt");

  if (existsSync(trPath)) {
    const text = readFileSync(trPath, "utf8").trim();
    if (text) notes["tr"] = text;
  }
  if (existsSync(enPath)) {
    const text = readFileSync(enPath, "utf8").trim();
    if (text) notes["en-US"] = text;
  }
  return notes;
}

function decodePrivateKey(rawBase64) {
  const cleaned = rawBase64.trim();
  if (cleaned.includes("BEGIN PRIVATE KEY")) {
    return cleaned.replace(/\\n/g, "\n");
  }
  return Buffer.from(cleaned.replace(/\s+/g, ""), "base64").toString("utf8");
}

function createAscJwt(keyId, issuerId, privateKeyPem) {
  const now = Math.floor(Date.now() / 1000);
  const header = { alg: "ES256", kid: keyId, typ: "JWT" };
  const payload = {
    iss: issuerId,
    iat: now,
    exp: now + 15 * 60,
    aud: "appstoreconnect-v1",
  };
  const signingInput = `${base64Url(JSON.stringify(header))}.${base64Url(JSON.stringify(payload))}`;
  const signer = createSign("SHA256");
  signer.update(signingInput);
  signer.end();
  // App Store Connect expects IEEE P1363 (r||s) raw signature format for ES256
  const signature = signer.sign({ key: privateKeyPem, dsaEncoding: "ieee-p1363" });
  return `${signingInput}.${base64Url(signature)}`;
}

async function ascRequest(jwt, method, path, body = null) {
  const url = path.startsWith("http") ? path : `${ASC_API_BASE}${path}`;
  const headers = {
    Authorization: `Bearer ${jwt}`,
    Accept: "application/json",
  };
  if (body !== null) {
    headers["Content-Type"] = "application/json";
  }

  const res = await fetch(url, {
    method,
    headers,
    body: body !== null ? JSON.stringify(body) : undefined,
  });

  if (res.status === 204) return null;

  const text = await res.text();
  let json = null;
  try {
    json = text ? JSON.parse(text) : null;
  } catch {
    json = { raw: text };
  }

  if (!res.ok) {
    const detail = json?.errors?.map((e) => `${e.code || e.status}: ${e.detail || e.title}`).join("; ") || text;
    throw new Error(`ASC API ${method} ${path} failed (${res.status}): ${detail}`);
  }
  return json;
}

function writeStepSummary(lines) {
  const summaryPath = process.env.GITHUB_STEP_SUMMARY;
  if (!summaryPath) return;
  appendFileSync(summaryPath, lines.join("\n") + "\n", "utf8");
}

async function main() {
  const versionString = readMarketingVersion();
  const releaseNotes = readReleaseNotes();

  const keyId = (process.env.ASC_API_KEY_ID || "").trim();
  const issuerId = (process.env.ASC_API_ISSUER_ID || "").trim();
  const privateKeyRaw = (process.env.ASC_API_KEY_P8_BASE64 || "").trim();

  if (dryRun) {
    console.log(
      JSON.stringify(
        {
          mode: "dry-run",
          bundleId: BUNDLE_ID,
          versionString,
          localesLoaded: Object.keys(releaseNotes),
          credentialsPresent: Boolean(keyId && issuerId && privateKeyRaw),
          statusOnly,
          attachBuild,
        },
        null,
        2
      )
    );
    return;
  }

  if (!keyId || !issuerId || !privateKeyRaw) {
    const msg =
      "ASC_API_KEY_ID, ASC_API_ISSUER_ID veya ASC_API_KEY_P8_BASE64 tanimli degil; App Store Connect taslak surumu atlandi.";
    console.log(`::warning::${msg}`);
    writeStepSummary([
      "### App Store Connect Taslak Sürüm ⚠️",
      `- ${msg}`,
      "- GitHub Settings > Secrets and variables > Actions altına 3 ASC secret'ını ekledikten sonra otomatik çalışacaktır.",
    ]);
    return;
  }

  const privateKeyPem = decodePrivateKey(privateKeyRaw);
  const jwt = createAscJwt(keyId, issuerId, privateKeyPem);

  // 1. Find App
  const appsRes = await ascRequest(jwt, "GET", `/apps?filter[bundleId]=${encodeURIComponent(BUNDLE_ID)}`);
  const app = appsRes?.data?.[0];
  if (!app) {
    throw new Error(`No App Store Connect app found for bundleId=${BUNDLE_ID}`);
  }
  const appId = app.id;
  const appName = app.attributes?.name || BUNDLE_ID;
  console.log(`[asc] Found app: ${appName} (id=${appId}, bundleId=${BUNDLE_ID})`);

  const summaryLines = [
    `### App Store Connect & Xcode Cloud (${appName} — v${versionString})`,
  ];

  // 2. Query Xcode Cloud recent build runs
  try {
    const ciProductRes = await ascRequest(jwt, "GET", `/apps/${appId}/ciProduct`);
    const ciProductId = ciProductRes?.data?.id;
    if (ciProductId) {
      const runsRes = await ascRequest(
        jwt,
        "GET",
        `/ciProducts/${ciProductId}/buildRuns?sort=-number&limit=3`
      );
      const runs = runsRes?.data || [];
      if (runs.length > 0) {
        summaryLines.push("#### Xcode Cloud Son Build'ler");
        for (const run of runs) {
          const a = run.attributes || {};
          const line = `- Build #${a.number ?? "?"}: \`${a.executionProgress || "UNKNOWN"}\` / \`${a.completionStatus || "IN_PROGRESS"}\` (${a.startedDate || a.createdDate || "-"})`;
          console.log(`[xcode-cloud] ${line}`);
          summaryLines.push(line);
        }
      } else {
        summaryLines.push("- **Xcode Cloud:** Henüz build run kaydı bulunamadı.");
      }
    }
  } catch (err) {
    console.log(`[xcode-cloud] Warning: could not query Xcode Cloud status: ${err.message}`);
    summaryLines.push(`- **Xcode Cloud:** Sorgulanamadı (${err.message})`);
  }

  if (statusOnly) {
    writeStepSummary(summaryLines);
    return;
  }

  // 3. Find or create PREPARE_FOR_SUBMISSION iOS version
  const versionsRes = await ascRequest(
    jwt,
    "GET",
    `/apps/${appId}/appStoreVersions?filter[platform]=IOS&filter[appStoreState]=PREPARE_FOR_SUBMISSION`
  );
  let draftVersion = versionsRes?.data?.[0] || null;
  let versionAction = "existing";

  if (draftVersion) {
    const currentVer = draftVersion.attributes?.versionString;
    if (currentVer !== versionString) {
      const patchRes = await ascRequest(jwt, "PATCH", `/appStoreVersions/${draftVersion.id}`, {
        data: {
          type: "appStoreVersions",
          id: draftVersion.id,
          attributes: { versionString },
        },
      });
      draftVersion = patchRes.data;
      versionAction = `updated (${currentVer} -> ${versionString})`;
    }
  } else {
    const createRes = await ascRequest(jwt, "POST", "/appStoreVersions", {
      data: {
        type: "appStoreVersions",
        attributes: {
          platform: "IOS",
          versionString,
          releaseType: "MANUAL",
        },
        relationships: {
          app: {
            data: { type: "apps", id: appId },
          },
        },
      },
    });
    draftVersion = createRes.data;
    versionAction = `created (${versionString})`;
  }

  console.log(`[asc] Draft version ${draftVersion.id}: ${versionAction}`);
  summaryLines.push(`- **Taslak Sürüm:** \`${versionString}\` (${versionAction}, durum: \`PREPARE_FOR_SUBMISSION\`, incelemeye gönderilmedi)`);

  // 4. Update whatsNew localizations
  if (Object.keys(releaseNotes).length > 0) {
    const locRes = await ascRequest(
      jwt,
      "GET",
      `/appStoreVersions/${draftVersion.id}/appStoreVersionLocalizations`
    );
    const localizations = locRes?.data || [];
    const updatedLocales = [];

    for (const loc of localizations) {
      const locale = loc.attributes?.locale;
      const note = releaseNotes[locale];
      if (!note) continue;
      await ascRequest(jwt, "PATCH", `/appStoreVersionLocalizations/${loc.id}`, {
        data: {
          type: "appStoreVersionLocalizations",
          id: loc.id,
          attributes: { whatsNew: note },
        },
      });
      updatedLocales.push(locale);
    }
    console.log(`[asc] Updated whatsNew for locales: ${updatedLocales.join(", ") || "none matched"}`);
    summaryLines.push(`- **Sürüm Notları (whatsNew):** ${updatedLocales.length ? updatedLocales.join(", ") : "Eşleşen yerelleştirme bulunamadı"}`);
  }

  // 5. Optionally attach latest VALID build
  if (attachBuild) {
    const buildsRes = await ascRequest(
      jwt,
      "GET",
      `/builds?filter[app]=${appId}&filter[processingState]=VALID&sort=-uploadedDate&limit=1`
    );
    const latestBuild = buildsRes?.data?.[0];
    if (latestBuild) {
      await ascRequest(jwt, "PATCH", `/appStoreVersions/${draftVersion.id}/relationships/build`, {
        data: { type: "builds", id: latestBuild.id },
      });
      const buildNum = latestBuild.attributes?.version || latestBuild.id;
      console.log(`[asc] Attached latest VALID build #${buildNum} to draft version ${versionString}`);
      summaryLines.push(`- **Bağlanan Build:** \`#${buildNum}\``);
    } else {
      console.log("[asc] No VALID build available to attach yet.");
      summaryLines.push("- **Bağlanan Build:** Henüz `VALID` durumunda build bulunamadı (Xcode Cloud tamamlandıktan sonra yeniden çalıştırılabilir).");
    }
  }

  writeStepSummary(summaryLines);
}

main().catch((err) => {
  console.error(`[asc] Error: ${err.message}`);
  process.exit(1);
});
