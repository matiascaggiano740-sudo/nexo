#!/usr/bin/env bash
# Run this end-to-end signed upgrade on each approved source HEAD; it is CI-only and never publishes.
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

# Compose owns the emulator's UiAutomation session. Do not launch `uiautomator dump`
# here: a second accessibility automation crashes Android 15/35. The instrumented test
# waits while this shell observes PackageInstallerActivity and taps only its native
# Update button. Then a fresh adb package query and a fresh instrumentation process
# verify the installed version and preserved user preferences.
installed=0
confirmed=0
echo 'Waiting for Android PackageInstaller; confirm Update only in the disposable CI emulator.' | tee "$ARTIFACTS/installer-confirmation.txt"
for attempt in $(seq 1 90); do
  adb shell dumpsys package com.nexo.launcher > "$ARTIFACTS/installed-package-dump.txt" 2>&1 || true
  if grep -Eq "versionCode=$TARGET_VERSION_CODE([[:space:]]|$)" "$ARTIFACTS/installed-package-dump.txt"; then installed=1; confirmed=1; break; fi
  adb shell dumpsys activity activities > "$ARTIFACTS/installer-activity-current.txt" 2>&1 || true
  top_line="$(grep -E 'mResumedActivity|topResumedActivity' "$ARTIFACTS/installer-activity-current.txt" | tail -n 1 || true)"
  if grep -Eq 'com\.(google\.)?android\.packageinstaller/com\.android\.packageinstaller\.PackageInstallerActivity' "$ARTIFACTS/installer-activity-current.txt"; then
    if (( attempt <= 3 )); then
      echo "Waiting for native confirmation screen to settle (attempt $attempt): $top_line" | tee -a "$ARTIFACTS/installer-confirmation.txt"
      sleep 2
      continue
    fi
    echo "Native Update screen foreground; tapping verified button (attempt $attempt): $top_line" | tee -a "$ARTIFACTS/installer-confirmation.txt"
    # Captured on this workflow's Android 35 Pixel 6: Update [798,1297][978,1439].
    adb shell input tap 888 1368
    confirmed=1
    sleep 2
    adb shell dumpsys package com.nexo.launcher > "$ARTIFACTS/installed-package-dump.txt" 2>&1 || true
    if grep -Eq "versionCode=$TARGET_VERSION_CODE([[:space:]]|$)" "$ARTIFACTS/installed-package-dump.txt"; then installed=1; break; fi
    adb shell dumpsys activity activities > "$ARTIFACTS/installer-activity-after-tap.txt" 2>&1 || true
    if ! grep -Eq 'com\.(google\.)?android\.packageinstaller/com\.android\.packageinstaller\.PackageInstallerActivity' "$ARTIFACTS/installer-activity-after-tap.txt"; then
      echo 'Native installer left confirmation screen; waiting for install result.' | tee -a "$ARTIFACTS/installer-confirmation.txt"
      sleep 3
    fi
    continue
  fi
  if ! kill -0 "$instrumentation_pid" 2>/dev/null; then
    wait "$instrumentation_pid" || true
    cat "$ARTIFACTS/ota-ui-instrumentation.txt"
    adb logcat -d -s NexoOtaE2E:I > "$ARTIFACTS/ota-flow-logcat-installer-failed.txt" 2>&1 || true
    echo 'OTA instrumentation ended before the signed candidate was installed.' >&2
    exit 1
  fi
  sleep 2
done
test "$confirmed" -eq 1 || { adb logcat -d -s NexoOtaE2E:I > "$ARTIFACTS/ota-flow-logcat-install-timeout.txt" 2>&1 || true; echo 'Timed out waiting for Android installer confirmation.' >&2; exit 1; }
test "$installed" -eq 1 || { echo 'Android PackageInstaller did not install the signed candidate.' >&2; exit 1; }
echo "Android PackageInstaller installed versionCode=$TARGET_VERSION_CODE." | tee -a "$ARTIFACTS/installer-confirmation.txt"
# Instrumentation is expected to be killed by Android while replacing its own package.
set +e
wait "$instrumentation_pid"
instrumentation_status=$?
set -e
echo "OTA instrumentation exit after package replacement=$instrumentation_status (expected if Android terminated the replaced test process)." | tee -a "$ARTIFACTS/installer-confirmation.txt"
# The handoff marker was verified from live logcat before proceeding; instrumentation
# stdout may only flush after Android replaces the running package.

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
