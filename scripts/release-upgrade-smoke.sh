#!/usr/bin/env bash
set -euo pipefail
: "${REFERENCE_APK:?}" "${CANDIDATE_APK:?}" "${EXPECTED_CERT_SHA256:?}"
: "${BASELINE_VERSION_CODE:?}" "${BASELINE_VERSION_NAME:?}" "${CANDIDATE_VERSION_CODE:?}" "${CANDIDATE_VERSION_NAME:?}"
for apk in "$REFERENCE_APK" "$CANDIDATE_APK"; do
  signer="$(apksigner verify --print-certs "$apk" | sed -n 's/.*certificate SHA-256 digest: //p' | head -n 1 | tr -d ':[:space:]' | tr '[:lower:]' '[:upper:]')"
  test "$signer" = "$(printf '%s' "$EXPECTED_CERT_SHA256" | tr -d ':[:space:]' | tr '[:lower:]' '[:upper:]')"
  app_id="$(aapt dump badging "$apk" | sed -n "s/^package: name='\\([^']*\\)'.*/\\1/p" | head -n 1)"
  test "$app_id" = 'com.nexo.launcher'
done
ref_badging="$(aapt dump badging "$REFERENCE_APK")"
candidate_badging="$(aapt dump badging "$CANDIDATE_APK")"
printf '%s\n' "$ref_badging" | grep -F "versionCode='$BASELINE_VERSION_CODE' versionName='$BASELINE_VERSION_NAME'" >/dev/null
printf '%s\n' "$candidate_badging" | grep -F "versionCode='$CANDIDATE_VERSION_CODE' versionName='$CANDIDATE_VERSION_NAME'" >/dev/null
test "$CANDIDATE_VERSION_CODE" -gt "$BASELINE_VERSION_CODE"
ref_install="$(adb install "$REFERENCE_APK")"
printf '%s\n' "$ref_install" | grep -F 'Success' >/dev/null
ref_dump="$(adb shell dumpsys package com.nexo.launcher)"
ref_uid="$(printf '%s\n' "$ref_dump" | sed -n 's/.*userId=\([0-9]*\).*/\1/p' | head -n 1)"
ref_data="$(printf '%s\n' "$ref_dump" | sed -n 's/.*dataDir=\([^ ]*\).*/\1/p' | head -n 1)"
test -n "$ref_uid" && test -n "$ref_data"
adb shell monkey -p com.nexo.launcher 1 >/dev/null
update_install="$(adb install -r "$CANDIDATE_APK")"
printf '%s\n' "$update_install" | grep -F 'Success' >/dev/null
updated_dump="$(adb shell dumpsys package com.nexo.launcher)"
updated_uid="$(printf '%s\n' "$updated_dump" | sed -n 's/.*userId=\([0-9]*\).*/\1/p' | head -n 1)"
updated_data="$(printf '%s\n' "$updated_dump" | sed -n 's/.*dataDir=\([^ ]*\).*/\1/p' | head -n 1)"
test "$ref_uid" = "$updated_uid" && test "$ref_data" = "$updated_data"
updated_signer="$(apksigner verify --print-certs "$CANDIDATE_APK" | sed -n 's/.*certificate SHA-256 digest: //p' | head -n 1 | tr -d ':[:space:]' | tr '[:lower:]' '[:upper:]')"
test "$updated_signer" = "$(printf '%s' "$EXPECTED_CERT_SHA256" | tr -d ':[:space:]' | tr '[:lower:]' '[:upper:]')"
echo "IN_PLACE_UPDATE=PASS version=$BASELINE_VERSION_NAME/$BASELINE_VERSION_CODE-to-$CANDIDATE_VERSION_NAME/$CANDIDATE_VERSION_CODE uid_unchanged=true dataDir_unchanged=true certificate=$updated_signer"
