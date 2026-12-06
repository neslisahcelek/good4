#!/bin/bash
set -euo pipefail

echo "--- ci_post_xcodebuild: Starting ---"

# Only export and upload after a successful Archive action.
if [[ "${CI_XCODEBUILD_ACTION:-}" != "archive" ]]; then
    echo "Skipping custom App Store upload (CI_XCODEBUILD_ACTION=${CI_XCODEBUILD_ACTION:-unset})."
    exit 0
fi

if [[ "${CI_XCODEBUILD_EXIT_CODE:-0}" != "0" ]]; then
    echo "Skipping custom App Store upload because xcodebuild failed (exit code ${CI_XCODEBUILD_EXIT_CODE})."
    exit 0
fi

if [[ "${SKIP_CUSTOM_APP_STORE_UPLOAD:-0}" == "1" ]]; then
    echo "Skipping custom App Store upload (SKIP_CUSTOM_APP_STORE_UPLOAD=1)."
    exit 0
fi

if [[ -z "${CI_ARCHIVE_PATH:-}" || ! -d "${CI_ARCHIVE_PATH}" ]]; then
    echo "ERROR: CI_ARCHIVE_PATH is missing or does not exist: ${CI_ARCHIVE_PATH:-unset}" >&2
    exit 1
fi

# ── 1. Validate required signing and App Store Connect API credentials ─────────
# Workaround for Apple's Xcode Cloud Cloud-Managed Remote Signing Unicode NFD bug:
# Accounts with non-ASCII characters (e.g. 'ş', 'Ç') get NFD decomposed strings in
# codesign --requirements via NSTask while the X.509 certificate subject.CN is NFC,
# causing App Store Connect ITMS-90035 ("Invalid Signature"). Signing locally with
# an imported Apple Distribution .p12 avoids remote signing and preserves NFC bytes.

MISSING_VARS=()
for var in IOS_DIST_CERT_P12_BASE64 IOS_DIST_CERT_PASSWORD ASC_API_KEY_P8_BASE64 ASC_API_KEY_ID ASC_API_ISSUER_ID; do
    if [[ -z "${!var:-}" ]]; then
        MISSING_VARS+=("$var")
    fi
done

if [[ ${#MISSING_VARS[@]} -gt 0 ]]; then
    echo "ERROR: Missing required Xcode Cloud environment variables for local signing/upload: ${MISSING_VARS[*]}" >&2
    echo "See docs/xcode-cloud.md for setup instructions." >&2
    exit 1
fi

IOS_TEAM_ID="${IOS_TEAM_ID:-NM79R577GW}"
IOS_BUNDLE_ID="${IOS_BUNDLE_ID:-com.good4.iosApp}"
IOS_UPLOAD_WAIT="${IOS_UPLOAD_WAIT:-1}"

WORK_DIR="$(mktemp -d "${TMPDIR:-/tmp}/good4-xccloud-export.XXXXXX")"
KEYCHAIN_PATH="$WORK_DIR/good4-signing.keychain-db"
ORIG_DEFAULT_KEYCHAIN="$(security default-keychain -d user 2>/dev/null | sed -e 's/^[[:space:]]*//' -e 's/[[:space:]]*$//' -e 's/^"//' -e 's/"$//' || true)"
ORIG_KEYCHAINS=()
while IFS= read -r kc; do
    kc_trimmed="$(echo "$kc" | sed -e 's/^[[:space:]]*//' -e 's/[[:space:]]*$//' -e 's/^"//' -e 's/"$//')"
    if [[ -n "$kc_trimmed" ]]; then
        ORIG_KEYCHAINS+=("$kc_trimmed")
    fi
done < <(security list-keychains -d user)

cleanup() {
    set +e
    if [[ ${#ORIG_KEYCHAINS[@]} -gt 0 ]]; then
        security list-keychains -d user -s "${ORIG_KEYCHAINS[@]}" >/dev/null 2>&1 || true
    fi
    if [[ -n "$ORIG_DEFAULT_KEYCHAIN" ]]; then
        security default-keychain -d user -s "$ORIG_DEFAULT_KEYCHAIN" >/dev/null 2>&1 || true
    fi
    if [[ -f "$KEYCHAIN_PATH" ]]; then
        security delete-keychain "$KEYCHAIN_PATH" >/dev/null 2>&1 || true
    fi
    rm -rf "$WORK_DIR"
}
trap cleanup EXIT

# ── 2. Import Apple Distribution .p12 into a temporary keychain ────────────────
echo "Setting up temporary signing keychain..."
KEYCHAIN_PASS="$(openssl rand -hex 24)"
security create-keychain -p "$KEYCHAIN_PASS" "$KEYCHAIN_PATH"
security set-keychain-settings "$KEYCHAIN_PATH"
security unlock-keychain -p "$KEYCHAIN_PASS" "$KEYCHAIN_PATH"
security default-keychain -d user -s "$KEYCHAIN_PATH"

if [[ ${#ORIG_KEYCHAINS[@]} -gt 0 ]]; then
    security list-keychains -d user -s "$KEYCHAIN_PATH" "${ORIG_KEYCHAINS[@]}"
else
    security list-keychains -d user -s "$KEYCHAIN_PATH"
fi

decode_base64_env() {
    local var_name="$1"
    local out_file="$2"
    if command -v python3 >/dev/null 2>&1; then
        python3 -c 'import base64, os, sys; sys.stdout.buffer.write(base64.b64decode("".join(os.environ[sys.argv[1]].split())))' "$var_name" > "$out_file"
    else
        (printf '%s' "${!var_name}" | tr -d '[:space:]'; printf '\n') | base64 --decode > "$out_file"
    fi
}

P12_PATH="$WORK_DIR/distribution.p12"
decode_base64_env IOS_DIST_CERT_P12_BASE64 "$P12_PATH"
chmod 600 "$P12_PATH"

security import "$P12_PATH" \
    -k "$KEYCHAIN_PATH" \
    -P "$IOS_DIST_CERT_PASSWORD" \
    -T /usr/bin/codesign \
    -T /usr/bin/security \
    -A >/dev/null

security set-key-partition-list -S apple-tool:,apple:,codesign: -s -k "$KEYCHAIN_PASS" "$KEYCHAIN_PATH" >/dev/null

CERT_LINE="$(security find-identity -v -p codesigning "$KEYCHAIN_PATH" | grep -E 'Apple Distribution|iPhone Distribution' | head -n 1 || true)"
if [[ -z "$CERT_LINE" ]]; then
    echo "ERROR: No valid Apple Distribution / iPhone Distribution signing identity found in imported .p12." >&2
    security find-identity -v -p codesigning "$KEYCHAIN_PATH" >&2 || true
    exit 1
fi
CERT_SHA1="$(echo "$CERT_LINE" | awk '{print $2}')"
echo "Imported local distribution identity: $CERT_SHA1"

# ── 3. Prepare App Store Connect API Key (.p8) ─────────────────────────────────
PRIVATE_KEYS_DIR="$WORK_DIR/private_keys"
mkdir -p "$PRIVATE_KEYS_DIR"
chmod 700 "$PRIVATE_KEYS_DIR"

ASC_KEY_PATH="$PRIVATE_KEYS_DIR/AuthKey_${ASC_API_KEY_ID}.p8"
decode_base64_env ASC_API_KEY_P8_BASE64 "$ASC_KEY_PATH"
chmod 600 "$ASC_KEY_PATH"
export API_PRIVATE_KEYS_DIR="$PRIVATE_KEYS_DIR"

# ── 4. Build ExportOptions.plist (manual profile if provided, else API auto) ───
EXPORT_OPTIONS_PLIST="$WORK_DIR/ExportOptions.plist"
EXPORT_DIR="$WORK_DIR/export"
mkdir -p "$EXPORT_DIR"

EXPORT_CMD=(
    xcodebuild -exportArchive
    -archivePath "$CI_ARCHIVE_PATH"
    -exportPath "$EXPORT_DIR"
    -exportOptionsPlist "$EXPORT_OPTIONS_PLIST"
)

if [[ -n "${IOS_PROVISIONING_PROFILE_BASE64:-}" ]]; then
    echo "Installing provided App Store provisioning profile (manual signing)..."
    PROFILE_TMP="$WORK_DIR/profile.mobileprovision"
    decode_base64_env IOS_PROVISIONING_PROFILE_BASE64 "$PROFILE_TMP"

    PROFILE_PLIST="$WORK_DIR/profile.plist"
    security cms -D -i "$PROFILE_TMP" > "$PROFILE_PLIST"
    PROFILE_UUID="$(/usr/libexec/PlistBuddy -c 'Print :UUID' "$PROFILE_PLIST")"
    PROFILE_NAME="$(/usr/libexec/PlistBuddy -c 'Print :Name' "$PROFILE_PLIST")"
    echo "Provisioning profile: $PROFILE_NAME ($PROFILE_UUID)"

    for prof_dir in \
        "$HOME/Library/Developer/Xcode/UserData/Provisioning Profiles" \
        "$HOME/Library/MobileDevice/Provisioning Profiles"; do
        mkdir -p "$prof_dir"
        cp "$PROFILE_TMP" "$prof_dir/${PROFILE_UUID}.mobileprovision"
    done

    cat > "$EXPORT_OPTIONS_PLIST" <<EOF
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
    <key>method</key>
    <string>app-store-connect</string>
    <key>destination</key>
    <string>export</string>
    <key>signingStyle</key>
    <string>manual</string>
    <key>signingCertificate</key>
    <string>${CERT_SHA1}</string>
    <key>teamID</key>
    <string>${IOS_TEAM_ID}</string>
    <key>provisioningProfiles</key>
    <dict>
        <key>${IOS_BUNDLE_ID}</key>
        <string>${PROFILE_UUID}</string>
    </dict>
    <key>uploadSymbols</key>
    <true/>
    <key>stripSwiftSymbols</key>
    <true/>
    <key>manageAppVersionAndBuildNumber</key>
    <false/>
</dict>
</plist>
EOF
else
    echo "Using automatic App Store provisioning via App Store Connect API key..."
    cat > "$EXPORT_OPTIONS_PLIST" <<EOF
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
    <key>method</key>
    <string>app-store-connect</string>
    <key>destination</key>
    <string>export</string>
    <key>signingStyle</key>
    <string>automatic</string>
    <key>teamID</key>
    <string>${IOS_TEAM_ID}</string>
    <key>uploadSymbols</key>
    <true/>
    <key>stripSwiftSymbols</key>
    <true/>
    <key>manageAppVersionAndBuildNumber</key>
    <false/>
</dict>
</plist>
EOF
    EXPORT_CMD+=(
        -allowProvisioningUpdates
        -authenticationKeyPath "$ASC_KEY_PATH"
        -authenticationKeyID "$ASC_API_KEY_ID"
        -authenticationKeyIssuerID "$ASC_API_ISSUER_ID"
    )
fi

# ── 5. Export signed App Store IPA locally (bypassing Xcode Cloud remote sign) ─
echo "Exporting archive for App Store Connect with local distribution certificate..."
"${EXPORT_CMD[@]}"

IPA_PATH="$(find "$EXPORT_DIR" -maxdepth 2 -name '*.ipa' | head -n 1 || true)"
if [[ -z "$IPA_PATH" || ! -f "$IPA_PATH" ]]; then
    echo "ERROR: Export succeeded but no .ipa was found in $EXPORT_DIR" >&2
    exit 1
fi
echo "Exported IPA: $IPA_PATH"

# ── 6. Strictly verify code signature & designated requirements before upload ──
echo "Verifying code signatures and designated requirements (NFC check)..."
VERIFY_DIR="$WORK_DIR/verify"
mkdir -p "$VERIFY_DIR"
unzip -q "$IPA_PATH" -d "$VERIFY_DIR"

APP_PATH="$(find "$VERIFY_DIR/Payload" -maxdepth 1 -name '*.app' | head -n 1 || true)"
if [[ -z "$APP_PATH" || ! -d "$APP_PATH" ]]; then
    echo "ERROR: Could not locate .app inside exported IPA." >&2
    exit 1
fi

SHORT_VER="$(/usr/libexec/PlistBuddy -c 'Print :CFBundleShortVersionString' "$APP_PATH/Info.plist" 2>/dev/null || echo 'unknown')"
BUILD_VER="$(/usr/libexec/PlistBuddy -c 'Print :CFBundleVersion' "$APP_PATH/Info.plist" 2>/dev/null || echo 'unknown')"
echo "Bundle version: $SHORT_VER ($BUILD_VER)"

codesign --verify --deep --strict -vvvv "$APP_PATH"
if [[ -d "$APP_PATH/Frameworks" ]]; then
    for fw in "$APP_PATH/Frameworks/"*.framework; do
        [[ -d "$fw" ]] || continue
        codesign --verify --strict -vvvv "$fw"
    done
fi
echo "All signatures satisfied their designated requirements!"

# ── 7. Upload verified IPA to App Store Connect ────────────────────────────────
echo "Uploading $IPA_PATH ($SHORT_VER build $BUILD_VER) to App Store Connect..."
ALTOOL_CMD=(
    xcrun altool --upload-package "$IPA_PATH"
    --api-key "$ASC_API_KEY_ID"
    --api-issuer "$ASC_API_ISSUER_ID"
    --show-progress
)
if [[ "$IOS_UPLOAD_WAIT" == "1" ]]; then
    ALTOOL_CMD+=(--wait)
fi

"${ALTOOL_CMD[@]}"

echo "--- ci_post_xcodebuild: Upload complete ($SHORT_VER build $BUILD_VER) ---"
