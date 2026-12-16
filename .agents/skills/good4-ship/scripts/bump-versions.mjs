#!/usr/bin/env node
import { readFileSync, writeFileSync } from "node:fs";
import { resolve, dirname } from "node:path";
import { fileURLToPath } from "node:url";

const __dirname = dirname(fileURLToPath(import.meta.url));
const repoRoot = resolve(__dirname, "../../../..");

const args = process.argv.slice(2);
const dryRun = args.includes("--dry-run");
const bumpPatch = args.includes("--bump-patch");
const bumpMinor = args.includes("--bump-minor");
const bumpMajor = args.includes("--bump-major");

let explicitVersion = null;
const versionIdx = args.indexOf("--version");
if (versionIdx !== -1) {
  explicitVersion = args[versionIdx + 1] ?? "";
  if (!/^\d+\.\d+\.\d+$/.test(explicitVersion)) {
    console.error(
      `[bump-versions] Invalid --version value "${explicitVersion}". Expected semantic version X.Y.Z (e.g., 1.3.1).`
    );
    process.exit(1);
  }
}

const versionModeCount = [Boolean(explicitVersion), bumpPatch, bumpMinor, bumpMajor].filter(Boolean).length;
if (versionModeCount > 1) {
  console.error(
    "[bump-versions] Specify at most one of --version <X.Y.Z>, --bump-patch, --bump-minor, or --bump-major."
  );
  process.exit(1);
}

const gradlePath = resolve(repoRoot, "composeApp/build.gradle.kts");
const pbxprojPath = resolve(repoRoot, "iosApp/iosApp.xcodeproj/project.pbxproj");

// 1. Android versionCode & versionName
const gradleContent = readFileSync(gradlePath, "utf8");
const androidCodeRegex = /(versionCode\s*=\s*providers\.gradleProperty\("good4\.versionCode"\)[\s\S]*?\.orElse\()(\d+)(\))/g;
const androidCodeMatches = [...gradleContent.matchAll(androidCodeRegex)];
if (androidCodeMatches.length !== 1) {
  console.error(
    `[bump-versions] Expected exactly 1 Android versionCode .orElse(<int>) block in composeApp/build.gradle.kts, found ${androidCodeMatches.length}.`
  );
  process.exit(1);
}

const androidNameRegex = /(versionName\s*=\s*providers\.gradleProperty\("good4\.versionName"\)[\s\S]*?\.orElse\(")(\d+\.\d+\.\d+)("\))/g;
const androidNameMatches = [...gradleContent.matchAll(androidNameRegex)];
if (androidNameMatches.length !== 1) {
  console.error(
    `[bump-versions] Expected exactly 1 Android versionName .orElse("X.Y.Z") block in composeApp/build.gradle.kts, found ${androidNameMatches.length}.`
  );
  process.exit(1);
}

const currentAndroidCode = Number.parseInt(androidCodeMatches[0][2], 10);
const nextAndroidCode = currentAndroidCode + 1;
const currentAndroidName = androidNameMatches[0][2];

// 2. iOS CURRENT_PROJECT_VERSION & MARKETING_VERSION
const pbxprojContent = readFileSync(pbxprojPath, "utf8");
const iosCodeRegex = /(CURRENT_PROJECT_VERSION\s*=\s*)(\d+)(;)/g;
const iosCodeMatches = [...pbxprojContent.matchAll(iosCodeRegex)];
if (iosCodeMatches.length === 0) {
  console.error(
    "[bump-versions] Could not find any CURRENT_PROJECT_VERSION = <int>; entries in iosApp/iosApp.xcodeproj/project.pbxproj."
  );
  process.exit(1);
}

const uniqueIosCodes = new Set(iosCodeMatches.map((m) => Number.parseInt(m[2], 10)));
if (uniqueIosCodes.size !== 1) {
  console.error(
    `[bump-versions] Inconsistent iOS CURRENT_PROJECT_VERSION values found (${[...uniqueIosCodes].join(", ")}). Resolve manually before bumping.`
  );
  process.exit(1);
}

const iosMarketingRegex = /(MARKETING_VERSION\s*=\s*)(\d+\.\d+\.\d+)(;)/g;
const iosMarketingMatches = [...pbxprojContent.matchAll(iosMarketingRegex)];
if (iosMarketingMatches.length === 0) {
  console.error(
    "[bump-versions] Could not find any MARKETING_VERSION = X.Y.Z; entries in iosApp/iosApp.xcodeproj/project.pbxproj."
  );
  process.exit(1);
}

const uniqueIosMarketing = new Set(iosMarketingMatches.map((m) => m[2]));
if (uniqueIosMarketing.size !== 1) {
  console.error(
    `[bump-versions] Inconsistent iOS MARKETING_VERSION values found (${[...uniqueIosMarketing].join(", ")}). Resolve manually before bumping.`
  );
  process.exit(1);
}

const currentIosCode = [...uniqueIosCodes][0];
const nextIosCode = currentIosCode + 1;
const currentIosMarketing = [...uniqueIosMarketing][0];

// Compute target visible version (versionName / MARKETING_VERSION)
let nextVersionName = currentAndroidName;
let nextMarketingVersion = currentIosMarketing;

if (versionModeCount === 1) {
  if (explicitVersion) {
    nextVersionName = explicitVersion;
    nextMarketingVersion = explicitVersion;
  } else {
    if (currentAndroidName !== currentIosMarketing) {
      console.error(
        `[bump-versions] Android versionName (${currentAndroidName}) and iOS MARKETING_VERSION (${currentIosMarketing}) differ. Pass --version <X.Y.Z> explicitly to align them.`
      );
      process.exit(1);
    }
    const [maj, min, pat] = currentAndroidName.split(".").map((n) => Number.parseInt(n, 10));
    const computed = bumpMajor
      ? `${maj + 1}.0.0`
      : bumpMinor
        ? `${maj}.${min + 1}.0`
        : `${maj}.${min}.${pat + 1}`;
    nextVersionName = computed;
    nextMarketingVersion = computed;
  }
}

let updatedGradle = gradleContent.replace(androidCodeRegex, `$1${nextAndroidCode}$3`);
let updatedPbxproj = pbxprojContent.replace(iosCodeRegex, `$1${nextIosCode}$3`);

if (versionModeCount === 1) {
  updatedGradle = updatedGradle.replace(androidNameRegex, `$1${nextVersionName}$3`);
  updatedPbxproj = updatedPbxproj.replace(iosMarketingRegex, `$1${nextMarketingVersion}$3`);
}

if (!dryRun) {
  writeFileSync(gradlePath, updatedGradle, "utf8");
  writeFileSync(pbxprojPath, updatedPbxproj, "utf8");
}

const modeLabel = dryRun ? "DRY-RUN" : "UPDATED";
const visibleVersionSummary =
  versionModeCount === 1
    ? `versionName/MARKETING_VERSION ${currentAndroidName}/${currentIosMarketing} -> ${nextVersionName} (${iosMarketingMatches.length} iOS configs)`
    : `versionName/MARKETING_VERSION unchanged (${currentAndroidName}/${currentIosMarketing})`;

console.log(
  `[bump-versions] ${modeLabel}: Android versionCode ${currentAndroidCode} -> ${nextAndroidCode}, iOS CURRENT_PROJECT_VERSION ${currentIosCode} -> ${nextIosCode} (${iosCodeMatches.length} configs), ${visibleVersionSummary}`
);
