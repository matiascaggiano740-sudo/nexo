#!/usr/bin/env bash
set -euo pipefail

: "${GITHUB_WORKSPACE:?}" "${RUNNER_TEMP:?}" "${EXPECTED_CERT_SHA256:?}" "${NEXO_STORE_PASSWORD:?}" "${NEXO_KEY_PASSWORD:?}" "${NEXO_UPGRADE_VERSION_CODE:?}" "${NEXO_UPGRADE_VERSION_NAME:?}"
ref_dir="$GITHUB_WORKSPACE/reference-input"
reference="$ref_dir/NEXO-1.0.22-1023-release.apk"
candidate="$GITHUB_WORKSPACE/app/build/outputs/apk/debug/app-debug.apk"
test_apk="$GITHUB_WORKSPACE/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"
signed_test="$RUNNER_TEMP/nexo-upgrade-test-instrumentation.apk"
installed_copy="$RUNNER_TEMP/nexo-installed-after-upgrade.apk"
report="$GITHUB_WORKSPACE/upgrade-e2e-report"
mkdir -p "$report"
summary="$report/summary.txt"
cleanup() {
  rm -f "$signed_test" "$installed_copy" "$GITHUB_WORKSPACE/nexo-release-final.p12"
  rm -rf "$ref_dir"
  find "$GITHUB_WORKSPACE/app/build/outputs" -type f -name '*.apk' -delete 2>/dev/null || true
}
trap cleanup EXIT

AAPT="$(find "$ANDROID_HOME/build-tools" -name aapt -type f | sort -V | tail -n 1)"
APKSIGNER="$(find "$ANDROID_HOME/build-tools" -name apksigner -type f | sort -V | tail -n 1)"
[[ -x "$AAPT" && -x "$APKSIGNER" && -s "$reference" && -s "$candidate" && -s "$test_apk" ]]

echo 'Reference metadata:' | tee "$summary"
cat "$ref_dir/metadata.txt" | tee -a "$summary"
reference_hash="$(sha256sum "$reference" | awk '{print toupper($1)}')"
test "$reference_hash" = '28BF1665F2EF5F4447D71475228CA6A3E966B32E6E41A09F76B547AA94D38F99'
reference_identity="$("$AAPT" dump badging "$reference" | sed -n '1p')"
echo "$reference_identity" | grep -F "package: name='com.nexo.launcher' versionCode='1023' versionName='1.0.22'"
certificate_from_signing_output() {
  printf '%s\n' "$1" | sed -n 's/.*certificate SHA-256 digest: //p' | head -n 1 | tr -d ':[:space:]' | tr '[:lower:]' '[:upper:]'
}
reference_signing="$("$APKSIGNER" verify --verbose --print-certs "$reference")"
test "$(certificate_from_signing_output "$reference_signing")" = "$EXPECTED_CERT_SHA256"

candidate_identity="$("$AAPT" dump badging "$candidate" | sed -n '1p')"
echo "$candidate_identity" | grep -F "package: name='com.nexo.launcher' versionCode='$NEXO_UPGRADE_VERSION_CODE' versionName='$NEXO_UPGRADE_VERSION_NAME'"
candidate_signing="$("$APKSIGNER" verify --verbose --print-certs "$candidate")"
test "$(certificate_from_signing_output "$candidate_signing")" = "$EXPECTED_CERT_SHA256"
candidate_hash="$(sha256sum "$candidate" | awk '{print toupper($1)}')"
echo "PREINSTALL_IDENTITY=PASS reference=1.0.22/1023 hash=$reference_hash candidate=$NEXO_UPGRADE_VERSION_NAME/$NEXO_UPGRADE_VERSION_CODE hash=$candidate_hash package=com.nexo.launcher certificate_sha256=$EXPECTED_CERT_SHA256" | tee -a "$summary"

# Fresh disposable CI emulator: first install baseline, then replace it in-place. Never uninstall or clear data.
install_reference="$(adb install "$reference")"
printf '%s\n' "$install_reference" | tee -a "$summary"
printf '%s\n' "$install_reference" | grep -F 'Success'
pre_dump="$(adb shell dumpsys package com.nexo.launcher | tr -d '\r')"
printf '%s\n' "$pre_dump" | grep -E 'versionCode=1023([[:space:]]|$)'
printf '%s\n' "$pre_dump" | grep -F 'versionName=1.0.22'
printf '%s\n' "$pre_dump" | grep -F 'com.nexo.launcher'
echo "REFERENCE_INSTALLED=PASS package=com.nexo.launcher versionCode=1023" | tee -a "$summary"

"$APKSIGNER" sign --ks "$GITHUB_WORKSPACE/nexo-release-final.p12" --ks-type PKCS12 \
  --ks-pass env:NEXO_STORE_PASSWORD --key-pass env:NEXO_KEY_PASSWORD \
  --ks-key-alias nexo --out "$signed_test" "$test_apk"
signed_test_details="$("$APKSIGNER" verify --verbose --print-certs "$signed_test")"
test "$(certificate_from_signing_output "$signed_test_details")" = "$EXPECTED_CERT_SHA256"
install_test="$(adb install "$signed_test")"
printf '%s\n' "$install_test" | tee -a "$summary"
printf '%s\n' "$install_test" | grep -F 'Success'

run_instrumentation() {
  local method="$1"
  local output="$report/${method}.txt"
  adb shell am instrument -w -e class "com.nexo.launcher.UpgradePersistenceTest#$method" \
    com.nexo.launcher.test/androidx.test.runner.AndroidJUnitRunner 2>&1 | tee "$output"
  grep -F 'OK (1 test)' "$output"
}
run_instrumentation seedUserDataBeforeUpgrade
run_instrumentation seedAndroidWidgetBindingBeforeUpgrade

echo 'Installing the temporary signed test build in place with adb install -r.' | tee -a "$summary"
install_update="$(adb install -r "$candidate")"
printf '%s\n' "$install_update" | tee -a "$summary"
printf '%s\n' "$install_update" | grep -F 'Success'
post_dump="$(adb shell dumpsys package com.nexo.launcher | tr -d '\r')"
printf '%s\n' "$post_dump" | grep -E "versionCode=$NEXO_UPGRADE_VERSION_CODE([[:space:]]|$)"
printf '%s\n' "$post_dump" | grep -F "versionName=$NEXO_UPGRADE_VERSION_NAME"
printf '%s\n' "$post_dump" | grep -F 'com.nexo.launcher'
installed_path="$(adb shell pm path com.nexo.launcher | tr -d '\r' | sed -n '1s/^package://p')"
test -n "$installed_path"
adb pull "$installed_path" "$installed_copy" >/dev/null
installed_signing="$("$APKSIGNER" verify --verbose --print-certs "$installed_copy")"
test "$(certificate_from_signing_output "$installed_signing")" = "$EXPECTED_CERT_SHA256"
echo "IN_PLACE_UPDATE=PASS adb_install_r=Success package=com.nexo.launcher versionCode=$NEXO_UPGRADE_VERSION_CODE installed_certificate=EXPECTED" | tee -a "$summary"
run_instrumentation updatedPackageKeepsRealLauncherPreferences
run_instrumentation updatedPackageKeepsWidgetPreferencesAndAndroidBindingWhenAvailable

adb logcat -d -s NexoUpgradeE2E:I > "$report/device-events.txt"
if grep -Fq 'WIDGET_SYSTEM_BINDING_SEEDED' "$report/device-events.txt" &&
   grep -Fq 'WIDGET_SYSTEM_BINDING_VERIFIED' "$report/device-events.txt"; then
  echo 'WIDGET_SYSTEM_BINDING=VERIFIED' | tee -a "$summary"
else
  echo 'WIDGET_SYSTEM_BINDING=UNVERIFIED emulator did not permit a real bound test widget; no successful system-state claim is made' | tee -a "$summary"
fi
echo 'PERSISTENCE=PASS verified real NEXO SharedPreferences keys and values for pages/folder contents/dock/current page/icon scale/recents/categories/theme/city/quote/wallpaper dim; photo URI/file payload not tested.' | tee -a "$summary"
echo 'DEVICE_SCOPE=disposable GitHub-hosted Android 35 emulator only; no physical device touched.' | tee -a "$summary"
