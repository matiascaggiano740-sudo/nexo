#!/usr/bin/env bash
set -euo pipefail

baseline_apk="visual-baseline/app-release.apk"
updated_apk="candidate/app-release.apk"
test_apk="$(find app/build/outputs/apk/androidTest -type f -name '*.apk' -print -quit)"
signed_test_apk="$(dirname "$test_apk")/visual-review-signed-androidTest.apk"
apksigner="$(find "$ANDROID_HOME/build-tools" -name apksigner -type f | sort -V | tail -n 1)"
runner="com.nexo.launcher.test/androidx.test.runner.AndroidJUnitRunner"
test_class="com.nexo.launcher.VisualSnapshotTest#capturesHomeAndDrawerForVisualComparison"
out="visual-snapshots"

mkdir -p "$out"
test -s "$baseline_apk" && test -s "$updated_apk" && test -s "$test_apk"
"$apksigner" sign \
  --ks "$GITHUB_WORKSPACE/nexo-release-final.p12" \
  --ks-type PKCS12 \
  --ks-pass env:NEXO_STORE_PASSWORD \
  --key-pass env:NEXO_KEY_PASSWORD \
  --ks-key-alias nexo \
  --out "$signed_test_apk" "$test_apk"

capture() {
  local apk="$1" label="$2"
  adb install -r "$apk"
  adb shell pm clear com.nexo.launcher >/dev/null
  adb install -r "$signed_test_apk"
  adb shell am force-stop com.nexo.launcher || true
  adb shell am instrument -w \
    -e class "$test_class" \
    -e snapshotLabel "$label" \
    "$runner" | tee "$out/$label-instrumentation.txt"
  grep -F 'OK (1 test)' "$out/$label-instrumentation.txt"
  adb pull "/sdcard/Android/data/com.nexo.launcher/files/nexo-visual-review/nexo-$label-home.png" "$out/nexo-$label-home.png"
  adb pull "/sdcard/Android/data/com.nexo.launcher/files/nexo-visual-review/nexo-$label-drawer.png" "$out/nexo-$label-drawer.png"
  adb shell am force-stop com.nexo.launcher || true
}

capture "$baseline_apk" before
capture "$updated_apk" after

for image in "$out"/*.png; do test -s "$image"; done
printf 'Captured emulator screenshots for baseline NEXO 1.0.4 and updated source.\n'
