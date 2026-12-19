#!/usr/bin/env bash
set -euo pipefail

ARTIFACTS="$GITHUB_WORKSPACE/ota-e2e-artifacts"
mkdir -p "$ARTIFACTS"
trap 'adb logcat -d -v threadtime > "$ARTIFACTS/failure-logcat.txt" 2>&1 || true' EXIT
APK="$GITHUB_WORKSPACE/app/build/outputs/ota-fixtures/ota-candidate-release.apk"
: "${TARGET_VERSION_CODE:?TARGET_VERSION_CODE must come from version.properties}"
: "${TARGET_VERSION_NAME:?TARGET_VERSION_NAME must come from version.properties}"
BASE_VERSION_CODE=$((TARGET_VERSION_CODE - 1))
OLD="$GITHUB_WORKSPACE/app/build/outputs/ota-fixtures/nexo-test-base-v${BASE_VERSION_CODE}.apk"
TEST_APK="$GITHUB_WORKSPACE/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"
SIGNED_TEST_APK="$GITHUB_WORKSPACE/app/build/outputs/ota-fixtures/app-debug-androidTest-signed.apk"
APKSIGNER="$(find "$ANDROID_HOME/build-tools" -name apksigner -type f | sort -V | tail -n 1)"

adb install "$OLD" | tee "$ARTIFACTS/install-base.txt"
"$APKSIGNER" sign --ks "$GITHUB_WORKSPACE/nexo-release-final.p12" --ks-type PKCS12 \
  --ks-pass env:NEXO_STORE_PASSWORD --key-pass env:NEXO_KEY_PASSWORD --ks-key-alias nexo \
  --out "$SIGNED_TEST_APK" "$TEST_APK"
test_cert="$("$APKSIGNER" verify --print-certs "$SIGNED_TEST_APK" | sed -n 's/.*certificate SHA-256 digest: //p' | head -n 1 | tr -d ':[:space:]' | tr '[:lower:]' '[:upper:]')"
test "$test_cert" = "$EXPECTED_CERT_SHA256"
"$APKSIGNER" verify --verbose "$SIGNED_TEST_APK" | tee "$ARTIFACTS/instrumentation-apk-signature.txt"
adb install "$SIGNED_TEST_APK" | tee "$ARTIFACTS/install-instrumentation.txt"
adb shell appops set com.nexo.launcher REQUEST_INSTALL_PACKAGES allow
adb shell pm grant com.nexo.launcher android.permission.REQUEST_INSTALL_PACKAGES >/dev/null 2>&1 || true

adb logcat -c
# Keep the instrumentation activity alive after it opens Android's installer. This keeps
# FileProvider alive while PackageInstaller stages the verified APK from its content URI.
adb shell am instrument -w \
  -e targetVersionCode "$TARGET_VERSION_CODE" \
  -e targetVersionName "$TARGET_VERSION_NAME" \
  -e class 'com.nexo.launcher.OtaEndToEndTest#realUpdaterRejectsBadHashThenOpensAndroidInstallerForVerifiedRelease' \
  com.nexo.launcher.test/androidx.test.runner.AndroidJUnitRunner > "$ARTIFACTS/ota-ui-instrumentation.txt" 2>&1 &
instrumentation_pid=$!
handoff_seen=0
for attempt in $(seq 1 240); do
  # am instrument may keep stdout buffered until the test exits. logcat is the
  # streaming source of truth while the test intentionally waits for installation.
  adb logcat -d -s NexoOtaE2E:I > "$ARTIFACTS/ota-flow-logcat-live.txt" 2>/dev/null || true
  if grep -Fq 'OTA_INSTALLER_HANDOFF_WAITING' "$ARTIFACTS/ota-flow-logcat-live.txt"; then handoff_seen=1; break; fi
  if ! kill -0 "$instrumentation_pid" 2>/dev/null; then
    cat "$ARTIFACTS/ota-ui-instrumentation.txt"
    adb logcat -d -s NexoOtaE2E:I > "$ARTIFACTS/ota-flow-logcat-failed-handoff.txt" 2>&1 || true
    echo 'OTA instrumentation ended before verified APK reached Android installer.' >&2
    exit 1
  fi
  sleep 1
done
test "$handoff_seen" -eq 1 || { cat "$ARTIFACTS/ota-ui-instrumentation.txt"; adb logcat -d -s NexoOtaE2E:I > "$ARTIFACTS/ota-flow-logcat-timeout.txt" 2>&1 || true; echo 'Timed out waiting for verified APK installer handoff.' >&2; exit 1; }
cat "$ARTIFACTS/ota-ui-instrumentation.txt"
adb logcat -d -s NexoOtaE2E:I > "$ARTIFACTS/ota-flow-logcat.txt" 2>&1

# The UI assertion is made while instrumentation is still holding FileProvider alive.
installer_seen=0
for attempt in $(seq 1 30); do
  adb shell dumpsys activity activities > "$ARTIFACTS/installer-activity-before-confirm.txt"
  grep -E 'mResumedActivity|topResumedActivity' "$ARTIFACTS/installer-activity-before-confirm.txt" | tee "$ARTIFACTS/installer-top-activity.txt" || true
  if grep -Eq 'com\.android\.packageinstaller|com\.google\.android\.packageinstaller|com\.android\.permissioncontroller|com\.google\.android\.permissioncontroller' "$ARTIFACTS/installer-top-activity.txt"; then installer_seen=1; break; fi
  sleep 1
done
test "$installer_seen" -eq 1 || { echo 'Android package installer did not remain in the foreground after OTA handoff.' >&2; exit 1; }

# Confirm only inside the disposable CI emulator, through Android's own installer UI.
installed=0
confirmed=0
for attempt in $(seq 1 25); do
  adb shell uiautomator dump /sdcard/nexo-installer-window.xml >/dev/null 2>&1 || true
  xml="$(adb shell cat /sdcard/nexo-installer-window.xml 2>/dev/null | tr -d '\r')"
  printf '%s\n' "$xml" > "$ARTIFACTS/installer-ui-attempt-$attempt.xml"
  action="$(printf '%s' "$xml" | python3 -c 'import sys,xml.etree.ElementTree as E; s=sys.stdin.read();
try:
 r=E.fromstring(s)
 nodes=list(r.iter("node"))
 for n in nodes:
  if n.get("package")=="android" and n.get("resource-id")=="android:id/aerr_wait" and n.get("clickable")=="true": print("wait|"+n.get("bounds","")); break
 else:
  for n in nodes:
   if n.get("clickable")=="true" and n.get("enabled")=="true" and n.get("text","").strip().lower() in {"install","update"}: print("install|"+n.get("bounds","")); break
except Exception: pass')"
  if [[ -n "$action" ]]; then
    kind="${action%%|*}"
    bounds="${action#*|}"
    read -r x y < <(python3 - "$bounds" <<'PY'
import re,sys
m=re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',sys.argv[1])
if not m: raise SystemExit(1)
a,b,c,d=map(int,m.groups());print((a+c)//2,(b+d)//2)
PY
)
    if [[ "$kind" == wait ]]; then
      echo "Emulator showed Android 'Pixel Launcher isn’t responding'; pressing system Wait at $bounds, attempt $attempt." | tee -a "$ARTIFACTS/installer-confirmation.txt"
      adb shell input tap "$x" "$y"
    else
      echo "Installer confirmation button bounds=$bounds center=$x,$y" | tee -a "$ARTIFACTS/installer-confirmation.txt"
      adb shell input tap "$x" "$y"
      confirmed=1
      break
    fi
  fi
  sleep 2
done
test "$confirmed" -eq 1 || { echo 'Could not find the Install/Update confirmation control in Android PackageInstaller UI.' >&2; exit 1; }

echo "Waiting for Android PackageInstaller to install versionCode=$TARGET_VERSION_CODE." | tee -a "$ARTIFACTS/installer-confirmation.txt"
for attempt in $(seq 1 60); do
  adb shell dumpsys package com.nexo.launcher > "$ARTIFACTS/installed-package-dump.txt" 2>&1 || true
  if grep -Eq "versionCode=$TARGET_VERSION_CODE([[:space:]]|$)" "$ARTIFACTS/installed-package-dump.txt"; then installed=1; break; fi
  sleep 2
done
test "$installed" -eq 1 || { echo 'Android installer did not complete the OTA update.' >&2; exit 1; }
echo "Android PackageInstaller installed versionCode=$TARGET_VERSION_CODE." | tee -a "$ARTIFACTS/installer-confirmation.txt"
# Instrumentation is expected to be killed by Android while replacing its own package.
set +e
wait "$instrumentation_pid"
instrumentation_status=$?
set -e
echo "OTA instrumentation exit after package replacement=$instrumentation_status (expected if Android terminated the replaced test process)." | tee -a "$ARTIFACTS/installer-confirmation.txt"
grep -Fq 'OTA_INSTALLER_HANDOFF_WAITING' "$ARTIFACTS/ota-ui-instrumentation.txt"

# Dismiss Android’s success screen before post-install instrumentation; while it remains open,
# Android can keep the just-updated launcher package frozen and reject process relaunch.
adb shell input keyevent 4
sleep 5
adb shell dumpsys activity activities > "$ARTIFACTS/installer-activity-after-install.txt" || true
# Run a fresh instrumented process against the updated app after Android killed the old activity.
set +e
timeout 120s adb shell am instrument -w \
  -e targetVersionCode "$TARGET_VERSION_CODE" \
  -e targetVersionName "$TARGET_VERSION_NAME" \
  -e class 'com.nexo.launcher.OtaPostInstallVerificationTest#installedCandidateHasVersionAndUserPreferencesSurvived' \
  com.nexo.launcher.test/androidx.test.runner.AndroidJUnitRunner 2>&1 | tee "$ARTIFACTS/post-install-instrumentation.txt"
post_status=${PIPESTATUS[0]}
set -e
if (( post_status != 0 )); then
  echo "Post-install instrumentation failed or timed out (exit=$post_status). Capturing device and package state." | tee "$ARTIFACTS/post-install-failure.txt"
  adb shell dumpsys package com.nexo.launcher > "$ARTIFACTS/post-install-package-dump.txt" 2>&1 || true
  adb shell dumpsys activity activities > "$ARTIFACTS/post-install-activities.txt" 2>&1 || true
  adb logcat -d -v threadtime > "$ARTIFACTS/post-install-logcat.txt" 2>&1 || true
  exit "$post_status"
fi
grep -Fq 'OK (1 test)' "$ARTIFACTS/post-install-instrumentation.txt" || { echo 'Post-install instrumentation did not report one passing test.' >&2; exit 1; }
adb logcat -d -s NexoOtaE2E:I > "$ARTIFACTS/ota-flow-logcat-final.txt" 2>&1
echo 'OTA E2E PASS: manifest error surfaced; bad hash rejected; verified APK handed to Android installer while FileProvider stayed alive; signed update installed; preferences preserved.' | tee "$ARTIFACTS/ota-e2e-result.txt"
