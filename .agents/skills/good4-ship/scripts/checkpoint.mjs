#!/usr/bin/env node
import { execFileSync } from "node:child_process";
import { existsSync, readFileSync, writeFileSync } from "node:fs";
import { resolve, dirname } from "node:path";
import { fileURLToPath } from "node:url";

const __dirname = dirname(fileURLToPath(import.meta.url));
const repoRoot = resolve(__dirname, "../../../..");

function git(args, { allowFailure = false } = {}) {
  try {
    return execFileSync("git", args, {
      cwd: repoRoot,
      encoding: "utf8",
      stdio: ["ignore", "pipe", "pipe"],
    }).trim();
  } catch (err) {
    if (allowFailure) return null;
    const stderr = err.stderr ? String(err.stderr).trim() : err.message;
    console.error(`[checkpoint] git ${args.join(" ")} failed: ${stderr}`);
    process.exit(1);
  }
}

function getStateFilePath() {
  const gitCommonDir = git(["rev-parse", "--git-common-dir"]);
  return resolve(repoRoot, gitCommonDir, "good4-ship-state.json");
}

function commitExists(sha) {
  if (!sha || !/^[0-9a-f]{7,40}$/i.test(sha)) return false;
  return git(["cat-file", "-e", `${sha}^{commit}`], { allowFailure: true }) !== null;
}

function getArg(args, flag) {
  const idx = args.indexOf(flag);
  if (idx === -1) return null;
  return args[idx + 1] ?? null;
}

const [command, ...rest] = process.argv.slice(2);

if (command === "read") {
  const statePath = getStateFilePath();
  const headSha = git(["rev-parse", "HEAD"]);

  let source = null;
  let baseSha = null;
  let savedState = null;

  if (existsSync(statePath)) {
    try {
      savedState = JSON.parse(readFileSync(statePath, "utf8"));
    } catch {
      savedState = null;
    }
  }

  const tagSha = git(["rev-parse", "--verify", "--quiet", "refs/tags/ship/last^{commit}"], {
    allowFailure: true,
  });

  if (tagSha && commitExists(tagSha)) {
    source = "tag:ship/last";
    baseSha = tagSha;
  } else if (savedState?.lastMainSha && commitExists(savedState.lastMainSha)) {
    source = "local-state";
    baseSha = savedState.lastMainSha;
  } else {
    const mergeBase = git(["merge-base", "HEAD", "origin/master"], { allowFailure: true });
    if (mergeBase && commitExists(mergeBase)) {
      source = "merge-base:origin/master";
      baseSha = mergeBase;
    }
  }

  const commitsRaw = baseSha
    ? git(["log", "--oneline", `${baseSha}..${headSha}`], { allowFailure: true }) ?? ""
    : "";
  const commits = commitsRaw ? commitsRaw.split(/\r?\n/).filter(Boolean) : [];

  console.log(
    JSON.stringify(
      {
        source,
        baseSha,
        headSha,
        commitCount: commits.length,
        commits,
        stateFile: statePath,
        lastSavedAt: savedState?.savedAt ?? null,
      },
      null,
      2
    )
  );
  process.exit(0);
}

if (command === "save") {
  const mainSha = getArg(rest, "--main-sha") || git(["rev-parse", "main"]);
  const masterSha = getArg(rest, "--master-sha") || git(["rev-parse", "master"], { allowFailure: true });
  const version = getArg(rest, "--version");
  const androidBuild = getArg(rest, "--android");
  const iosBuild = getArg(rest, "--ios");
  const pushTag = rest.includes("--push-tag");

  if (!commitExists(mainSha)) {
    console.error(`[checkpoint] Invalid or unknown --main-sha: ${mainSha}`);
    process.exit(1);
  }

  const fullMainSha = git(["rev-parse", mainSha]);
  const statePath = getStateFilePath();
  const payload = {
    lastMainSha: fullMainSha,
    lastMasterSha: masterSha && commitExists(masterSha) ? git(["rev-parse", masterSha]) : null,
    version: version ?? null,
    androidBuild: androidBuild ? Number.parseInt(androidBuild, 10) : null,
    iosBuild: iosBuild ? Number.parseInt(iosBuild, 10) : null,
    tag: "ship/last",
    savedAt: new Date().toISOString(),
  };

  writeFileSync(statePath, JSON.stringify(payload, null, 2) + "\n", "utf8");
  git(["tag", "-f", "ship/last", fullMainSha]);

  if (pushTag) {
    git(["push", "-f", "origin", "refs/tags/ship/last"]);
  }

  console.log(
    `[checkpoint] Saved ship/last -> ${fullMainSha.slice(0, 8)} (local: ${statePath}, pushedTag: ${pushTag})`
  );
  process.exit(0);
}

console.error("Usage:");
console.error("  node checkpoint.mjs read");
console.error(
  "  node checkpoint.mjs save [--main-sha <sha>] [--master-sha <sha>] [--version <X.Y.Z>] [--android <N>] [--ios <M>] [--push-tag]"
);
process.exit(1);
