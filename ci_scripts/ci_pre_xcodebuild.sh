#!/bin/bash
set -euo pipefail

echo "--- ci_pre_xcodebuild: Starting ---"

REPO_ROOT="${CI_PRIMARY_REPOSITORY_PATH:-.}"
IOS_DIR="$REPO_ROOT/iosApp"

# ── 1. Firebase GoogleService-Info.plist ─────────────────────────────────────────
# Files are gitignored. Provide Base64-encoded content as an Xcode Cloud env var:
#   GOOGLE_SERVICE_INFO_PROD_BASE64
#   GOOGLE_SERVICE_INFO_TEST_BASE64 (optional)
#
# To encode: base64 -i iosApp/GoogleService-Info-Prod.plist | pbcopy

decode_base64_env() {
    local var_name="$1"
    local out_file="$2"
    if command -v python3 >/dev/null 2>&1; then
        python3 -c 'import base64, os, sys; sys.stdout.buffer.write(base64.b64decode("".join(os.environ[sys.argv[1]].split())))' "$var_name" > "$out_file"
    else
        (printf '%s' "${!var_name}" | tr -d '[:space:]'; printf '\n') | base64 --decode > "$out_file"
    fi
}

if [[ -n "${GOOGLE_SERVICE_INFO_PROD_BASE64:-}" ]]; then
    echo "Writing GoogleService-Info-Prod.plist from environment variable..."
    decode_base64_env GOOGLE_SERVICE_INFO_PROD_BASE64 "$IOS_DIR/GoogleService-Info-Prod.plist"
elif [[ -f "$IOS_DIR/GoogleService-Info-Prod.plist" ]]; then
    echo "Using existing GoogleService-Info-Prod.plist"
else
    echo "ERROR: GOOGLE_SERVICE_INFO_PROD_BASE64 is not set and $IOS_DIR/GoogleService-Info-Prod.plist is missing" >&2
    exit 1
fi

if [[ -n "${GOOGLE_SERVICE_INFO_TEST_BASE64:-}" ]]; then
    echo "Writing GoogleService-Info-Test.plist from environment variable..."
    decode_base64_env GOOGLE_SERVICE_INFO_TEST_BASE64 "$IOS_DIR/GoogleService-Info-Test.plist"
fi

# ── 2. Environment Variables ────────────────────────────────────────────────────
# Ensure JAVA_HOME is set in case xcodebuild invokes gradlew
if [ -z "${JAVA_HOME:-}" ] || [ ! -x "${JAVA_HOME:-}/bin/java" ]; then
    if [ -x "/usr/libexec/java_home" ] && /usr/libexec/java_home -v 17 >/dev/null 2>&1; then
        export JAVA_HOME="$(/usr/libexec/java_home -v 17)"
    elif [ -d "$HOME/.jdk/Contents/Home" ]; then
        export JAVA_HOME="$HOME/.jdk/Contents/Home"
    fi
fi
if [ -n "${JAVA_HOME:-}" ]; then
    export PATH="$JAVA_HOME/bin:$PATH"
fi

# ── 3. Auto-increment build number in Xcode Cloud ──────────────────────────────
# Project uses GENERATE_INFOPLIST_FILE = YES, so update CURRENT_PROJECT_VERSION
# in project.pbxproj directly (avoids agvtool's "Cannot find .../YES" warning and
# avoids mutating Info.plist).
if [[ -n "${CI_BUILD_NUMBER:-}" ]]; then
    PBXPROJ="$IOS_DIR/iosApp.xcodeproj/project.pbxproj"
    BASE_VERSION="$(grep -m 1 'CURRENT_PROJECT_VERSION = ' "$PBXPROJ" | tr -dc '0-9' || true)"
    if [[ -z "$BASE_VERSION" ]]; then
        BASE_VERSION=24
    fi
    NEW_BUILD_NUM=$((BASE_VERSION + CI_BUILD_NUMBER))
    echo "Updating CURRENT_PROJECT_VERSION to $NEW_BUILD_NUM (base $BASE_VERSION + CI_BUILD_NUMBER $CI_BUILD_NUMBER)..."
    sed -i '' -E "s/(CURRENT_PROJECT_VERSION = )[0-9]+;/\1${NEW_BUILD_NUM};/g" "$PBXPROJ"
fi

# ── 4. Build environment info ───────────────────────────────────────────────────
echo "Xcode version: $(xcodebuild -version | head -1)"
echo "macOS version: $(sw_vers -productVersion)"
if command -v java >/dev/null 2>&1; then
    echo "Java version:  $(java -version 2>&1 | head -1)"
fi

echo "--- ci_pre_xcodebuild: Done ---"
