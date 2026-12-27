#!/usr/bin/env bash
set -euo pipefail

DIAG="app/build/diagnostics/home-suite"
mkdir -p "$DIAG"
printf 'captured_at=%s\nserial=%s\n' "$(date -u '+%Y-%m-%dT%H:%M:%SZ')" "${ANDROID_SERIAL:-emulator-5554}" > "$DIAG/device.txt"
adb devices -l >> "$DIAG/device.txt" 2>&1
adb -s "${ANDROID_SERIAL:-emulator-5554}" get-state | tee -a "$DIAG/device.txt"

test_filter="${NEXO_HOME_TEST_FILTER:-com.nexo.launcher.HomeNavigationTest}"
isolation_status=0
if [[ "$test_filter" != "nexo-test-isolation-audit" ]]; then
  case "$test_filter" in
    ''|*[!A-Za-z0-9_.,#]*)
      echo "Invalid NEXO_HOME_TEST_FILTER: use only package/class/method names, commas, and # separators." >&2
      exit 2
      ;;
  esac
fi

# Keep all Base64 review-capture fragments in the emulator log buffer until collection.
adb -s "${ANDROID_SERIAL:-emulator-5554}" logcat -G 16M || true

# Use a deterministic per-app locale so assertions that intentionally check Spanish copy do not
# depend on whichever system language the disposable API 35 emulator boots with.
gradle installDebug --no-daemon
adb -s "${ANDROID_SERIAL:-emulator-5554}" shell cmd locale set-app-locales com.nexo.launcher --locales es-AR
adb -s "${ANDROID_SERIAL:-emulator-5554}" shell settings put secure show_ime_with_hard_keyboard 1
ime_hardware_policy="$(adb -s "${ANDROID_SERIAL:-emulator-5554}" shell settings get secure show_ime_with_hard_keyboard | tr -d '\r')"
test "$ime_hardware_policy" = '1'
printf 'NEXO_TEST_IME_WITH_HARD_KEYBOARD=%s\n' "$ime_hardware_policy" | tee -a "$DIAG/device.txt"
# Verify the selected IME service is installed and bound before entering the IME-dependent test.
default_ime="$(adb -s "${ANDROID_SERIAL:-emulator-5554}" shell settings get secure default_input_method | tr -d '\r')"
ime_list="$(adb -s "${ANDROID_SERIAL:-emulator-5554}" shell ime list -s | tr -d '\r')"
printf 'NEXO_TEST_DEFAULT_IME=%s\n' "$default_ime" | tee -a "$DIAG/device.txt"
printf 'NEXO_TEST_IME_LIST=%s\n' "$ime_list" | tee -a "$DIAG/device.txt"
test -n "$default_ime"
printf '%s\n' "$ime_list" | grep -Fx "$default_ime" >/dev/null
adb -s "${ANDROID_SERIAL:-emulator-5554}" shell ime enable "$default_ime" | tee -a "$DIAG/device.txt"
adb -s "${ANDROID_SERIAL:-emulator-5554}" shell ime set "$default_ime" | tee -a "$DIAG/device.txt"
adb -s "${ANDROID_SERIAL:-emulator-5554}" shell settings put system show_touches 1
adb -s "${ANDROID_SERIAL:-emulator-5554}" shell dumpsys input_method > "$DIAG/input-method-before-tests.txt"
ime_ready=0
for attempt in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15; do
  ime_state="$(adb -s "${ANDROID_SERIAL:-emulator-5554}" shell dumpsys input_method | tr -d '\r')"
  if printf '%s\n' "$ime_state" | grep -E "mCur(MethodId|Id)=$default_ime" >/dev/null && printf '%s\n' "$ime_state" | grep -E 'mCurToken=.*Binder|mCurToken:.*Binder' >/dev/null; then
    ime_ready=1
    printf 'NEXO_TEST_IME_READY=1 attempt=%s\n' "$attempt" | tee -a "$DIAG/device.txt"
    break
  fi
  sleep 2
done
test "$ime_ready" = '1'

app_locales="$(adb -s "${ANDROID_SERIAL:-emulator-5554}" shell cmd locale get-app-locales com.nexo.launcher | tr -d '\r')"
printf 'NEXO_TEST_APP_LOCALES=%s\n' "$app_locales" | tee -a "$DIAG/device.txt"
printf '%s' "$app_locales" | grep -F 'es-AR' >/dev/null

RESULTS='app/build/outputs/androidTest-results/connected/debug'
REPORTS='app/build/reports/androidTests/connected/debug'
run_instrumented_filter() {
  local label="$1"
  local filter="$2"
  local output_dir="$DIAG/individual/$label"
  mkdir -p "$output_dir"
  rm -rf "$RESULTS" "$REPORTS"
  printf '\n=== %s | %s ===\n' "$label" "$filter" | tee "$output_dir/run.log"
  set +e
  gradle connectedDebugAndroidTest --no-daemon \
    "-Pandroid.testInstrumentationRunnerArguments.class=$filter" \
    2>&1 | tee -a "$output_dir/run.log"
  local status=${PIPESTATUS[0]}
  set -e
  printf '%s\n' "$status" > "$output_dir/gradle-exit-code.txt"
  if [[ -d "$RESULTS" ]]; then cp -R "$RESULTS" "$output_dir/androidTest-results"; fi
  if [[ -d "$REPORTS" ]]; then cp -R "$REPORTS" "$output_dir/androidTest-reports"; fi
  set +e
  python3 - "$output_dir/androidTest-results" "$output_dir/junit-summary.txt" "$filter" <<'PY'
from pathlib import Path
import sys
import xml.etree.ElementTree as ET
root = Path(sys.argv[1])
summary = Path(sys.argv[2])
selector = sys.argv[3]
files = sorted(root.rglob('TEST-*.xml')) if root.exists() else []
tests = failures = errors = skipped = 0
names = []
failures_found = []
for path in files:
    tree = ET.parse(path)
    for case in tree.iter('testcase'):
        name = case.attrib.get('name', '')
        names.append(name)
        tests += 1
        for child in case:
            if child.tag == 'failure':
                failures += 1
                failures_found.append(f"FAIL {case.attrib.get('classname')}#{name}: {child.attrib.get('message', '')}")
            elif child.tag == 'error':
                errors += 1
                failures_found.append(f"ERROR {case.attrib.get('classname')}#{name}: {child.attrib.get('message', '')}")
            elif child.tag == 'skipped':
                skipped += 1
expected = [part.rsplit('#', 1)[1] for part in selector.split(',') if '#' in part]
missing = [name for name in expected if name not in names]
lines = [f'filter={selector}', f'junit_files={len(files)}', f'tests={tests}',
         f'failures={failures}', f'errors={errors}', f'skipped={skipped}',
         'execution_order=' + ','.join(names), *failures_found]
if missing:
    lines.append('MISSING_EXPECTED=' + ','.join(missing))
summary.write_text('\n'.join(lines) + '\n')
print(summary.read_text(), end='')
if tests == 0 or failures or errors or missing:
    raise SystemExit('Instrumented filter failed or did not execute the expected test methods.')
PY
  local parse_status=$?
  set -e
  printf '%s\t%s\tgradle=%s\tresults=%s\n' "$label" "$filter" "$status" "$parse_status" | tee -a "$DIAG/ordered-run-summary.txt"
  [[ "$status" -eq 0 && "$parse_status" -eq 0 ]]
}

if [[ "$test_filter" == "nexo-test-isolation-audit" ]]; then
  drawer='com.nexo.launcher.HomeNavigationTest#drawerSearchResultLaunchesTheMatchingInstalledPackageAndReturnsToHome'
  widget='com.nexo.launcher.HomeNavigationTest#widgetCanBeRemovedFromLiveEditWithoutRemovingItsProviderApp'
  : > "$DIAG/ordered-run-summary.txt"
  isolation_status=0
  # Isolated runs prove each method establishes its own preconditions. Re-run in reverse order
  # on the same emulator so persisted test state cannot mask hidden order dependencies. Keep
  # collecting evidence after a failure; never let one method suppress the full-suite run.
  run_instrumented_filter widget-first "$widget" || isolation_status=1
  run_instrumented_filter drawer-second "$drawer" || isolation_status=1
  run_instrumented_filter drawer-first "$drawer" || isolation_status=1
  run_instrumented_filter widget-second "$widget" || isolation_status=1
  printf 'isolation_status=%s\n' "$isolation_status" >> "$DIAG/ordered-run-summary.txt"
  test_filter='com.nexo.launcher.HomeNavigationTest'
fi

printf 'instrumentation_filter=%s\n' "$test_filter" | tee -a "$DIAG/device.txt"
rm -rf "$RESULTS" "$REPORTS"
set +e
gradle connectedDebugAndroidTest --no-daemon \
  "-Pandroid.testInstrumentationRunnerArguments.class=$test_filter" \
  2>&1 | tee "$DIAG/gradle-connected-home-suite.log"
gradle_status=${PIPESTATUS[0]}
set -e
printf '%s\n' "$gradle_status" > "$DIAG/gradle-exit-code.txt"
# Rebuild actual PNGs from Base64 chunks emitted by the instrumentation test; app data is removed by the runner.
mkdir -p "$DIAG/icon-review"
if adb -s "${ANDROID_SERIAL:-emulator-5554}" logcat -d -s NexoIconReview:I > "$DIAG/icon-review-logcat.txt" 2>&1; then
  python3 - "$DIAG/icon-review-logcat.txt" "$DIAG/icon-review" <<'PYSCREEN'
from pathlib import Path
import base64, re, sys
log = Path(sys.argv[1]).read_text(errors='replace')
out = Path(sys.argv[2]); chunks = {}
for line in log.splitlines():
    match = re.search(r'NexoIconReview\s*:\s*(original|dark|white|tinted)\|(\d+)\|(\d+)\|([A-Za-z0-9+/=]+)', line)
    if match:
        name, index, total, data = match.groups()
        chunks.setdefault(name, {})[int(index)] = (int(total), data)
for name, group in chunks.items():
    total = next(iter(group.values()))[0]
    if len(group) != total or any(item[0] != total for item in group.values()):
        continue
    payload = ''.join(group[i][1] for i in range(total))
    (out / ('drawer-' + name + '.jpg')).write_bytes(base64.b64decode(payload))
print('captured styles: ' + ','.join(sorted(chunks)))
PYSCREEN
fi
# Capture emulator/process evidence after instrumentation returns and before the runner shuts it down.
# Every diagnostic is best-effort and must not overwrite the Gradle test exit status.
serial="${ANDROID_SERIAL:-emulator-5554}"
capture_dump() {
  local name="$1"; shift
  local output="$DIAG/$name"
  if "$@" >"$output" 2>&1; then
    printf 'capture=ok\n' >> "$output"
  else
    local dump_status=$?
    printf '\ncapture=failed status=%s\n' "$dump_status" >> "$output"
  fi
}
capture_dump logcat-all.txt adb -s "$serial" logcat -b all -d
capture_dump logcat-crash.txt adb -s "$serial" logcat -b crash -d
capture_dump dropbox-data-app-crash.txt adb -s "$serial" shell dumpsys dropbox --print data_app_crash
capture_dump dropbox-data-app-native-crash.txt adb -s "$serial" shell dumpsys dropbox --print data_app_native_crash
capture_dump dropbox-system-app-anr.txt adb -s "$serial" shell dumpsys dropbox --print system_app_anr
if adb -s "$serial" shell dumpsys activity processes 2>&1 | grep -i nexo > "$DIAG/activity-processes-nexo.txt"; then
  printf 'capture=ok\n' >> "$DIAG/activity-processes-nexo.txt"
else
  dump_status=$?
  printf 'capture=failed-or-no-match status=%s\n' "$dump_status" >> "$DIAG/activity-processes-nexo.txt"
fi
if adb -s "$serial" shell dumpsys meminfo 2>&1 | head -80 > "$DIAG/meminfo-head-80.txt"; then
  printf 'capture=ok (first 80 lines)\n' >> "$DIAG/meminfo-head-80.txt"
else
  dump_status=$?
  printf 'capture=failed status=%s\n' "$dump_status" >> "$DIAG/meminfo-head-80.txt"
fi

if [[ -d "$RESULTS" ]]; then
  python3 - "$RESULTS" "$DIAG/junit-summary.txt" <<'PY'
from pathlib import Path
import sys
import xml.etree.ElementTree as ET
root = Path(sys.argv[1])
summary = Path(sys.argv[2])
files = sorted(root.rglob('TEST-*.xml'))
if not files:
    raise SystemExit('No connected Android test JUnit XML reports were produced.')
tests = failures = errors = skipped = 0
failure_lines = []
for path in files:
    try:
        tree = ET.parse(path)
    except ET.ParseError as exc:
        raise SystemExit(f'Invalid JUnit XML {path}: {exc}')
    for case in tree.iter('testcase'):
        tests += 1
        for child in case:
            if child.tag == 'failure':
                failures += 1
                failure_lines.append(f"FAIL {case.attrib.get('classname')}#{case.attrib.get('name')}: {child.attrib.get('message', '')}")
            elif child.tag == 'error':
                errors += 1
                failure_lines.append(f"ERROR {case.attrib.get('classname')}#{case.attrib.get('name')}: {child.attrib.get('message', '')}")
            elif child.tag == 'skipped':
                skipped += 1
summary.write_text('\n'.join([f'junit_files={len(files)}', f'tests={tests}', f'failures={failures}', f'errors={errors}', f'skipped={skipped}', *failure_lines]) + '\n')
print(summary.read_text(), end='')
if tests == 0 or failures or errors:
    raise SystemExit('Instrumented Home navigation regression suite failed.')
PY
else
  echo "Missing connected Android test results directory: $RESULTS" | tee "$DIAG/missing-results.txt" >&2
  exit 3
fi
if [[ "$gradle_status" -ne 0 || "$isolation_status" -ne 0 ]]; then
  echo "Instrumented validation failed: full_suite_gradle=$gradle_status isolated_matrix=$isolation_status" >&2
  exit 1
fi
exit 0
