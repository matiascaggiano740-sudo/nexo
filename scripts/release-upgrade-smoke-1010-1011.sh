#!/usr/bin/env bash
set -euo pipefail
set -x

package='com.nexo.launcher'
test -s "$REFERENCE_APK"
test -s "$CANDIDATE_APK"
test -n "$EXPECTED_CERT_SHA256"
apksigner="$(find "$ANDROID_HOME/build-tools" -name apksigner -type f | sort -V | tail -n 1)"
test -x "$apksigner"

# Verify both packages are signed by the permanent NEXO certificate before touching the emulator.
for apk in "$REFERENCE_APK" "$CANDIDATE_APK"; do
  "$apksigner" verify --verbose "$apk"
  signer="$("$apksigner" verify --print-certs "$apk" | sed -n 's/.*certificate SHA-256 digest: //p' | head -n 1 | tr -d ':[:space:]' | tr '[:lower:]' '[:upper:]')"
  test "$signer" = "$EXPECTED_CERT_SHA256"
done

if adb shell pm list packages | tr -d '\r' | grep -Fx "package:$package"; then
  echo 'ERROR: disposable emulator unexpectedly already has NEXO.' >&2
  exit 1
fi

ref_install="$(adb install "$REFERENCE_APK")"
printf '%s\n' "$ref_install"
printf '%s\n' "$ref_install" | grep -Fx 'Success'
ref_dump="$(adb shell dumpsys package "$package" | tr -d '\r')"
printf '%s\n' "$ref_dump" | grep -F 'versionCode=1010' >/dev/null
ref_uid="$(printf '%s\n' "$ref_dump" | grep -m1 'uid=' | sed 's/.*uid=//')"
ref_data="$(printf '%s\n' "$ref_dump" | grep -m1 'dataDir=' | sed 's/.*dataDir=//')"
test -n "$ref_uid" && test -n "$ref_data"
echo "REFERENCE_INSTALLED=PASS versionCode=1010 uid=$ref_uid dataDir=$ref_data"

update_install="$(adb install -r "$CANDIDATE_APK")"
printf '%s\n' "$update_install"
printf '%s\n' "$update_install" | grep -Fx 'Success'
updated_dump="$(adb shell dumpsys package "$package" | tr -d '\r')"
printf '%s\n' "$updated_dump" | grep -F 'versionCode=1011' >/dev/null
printf '%s\n' "$updated_dump" | grep -F 'versionName=1.0.10' >/dev/null
updated_uid="$(printf '%s\n' "$updated_dump" | grep -m1 'uid=' | sed 's/.*uid=//')"
updated_data="$(printf '%s\n' "$updated_dump" | grep -m1 'dataDir=' | sed 's/.*dataDir=//')"
test "$updated_uid" = "$ref_uid"
test "$updated_data" = "$ref_data"

installed_apk="$(adb shell pm path "$package" | head -n1 | sed 's/^package://' | tr -d '\r')"
adb pull "$installed_apk" "$RUNNER_TEMP/nexo-installed-release.apk" >/dev/null
signer="$("$apksigner" verify --print-certs "$RUNNER_TEMP/nexo-installed-release.apk" | sed -n 's/.*certificate SHA-256 digest: //p' | head -n 1 | tr -d ':[:space:]' | tr '[:lower:]' '[:upper:]')"
test "$signer" = "$EXPECTED_CERT_SHA256"

adb shell monkey -p "$package" -c android.intent.category.LAUNCHER 1
launched=0
for attempt in $(seq 1 30); do
  if adb shell dumpsys activity activities | tr -d '\r' | grep -E 'topResumedActivity|mResumedActivity' | grep -F "$package/" >/dev/null; then
    launched=1
    break
  fi
  sleep 1
done
test "$launched" -eq 1
pid="$(adb shell pidof "$package" | tr -d '\r')"
test -n "$pid"

echo "IN_PLACE_UPDATE=PASS method=adb_install_r version=1010-to-1011 uid_unchanged=true dataDir_unchanged=true certificate=$signer"
echo "LAUNCH=PASS package=$package pid=$pid resumed_activity=true"
echo 'SAFETY=PASS no adb uninstall, pm clear, factory reset, or physical device access was used.'
