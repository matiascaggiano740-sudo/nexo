#!/usr/bin/env bash
set -euo pipefail

DIAG="app/build/diagnostics/home-suite"
mkdir -p "$DIAG"
printf 'captured_at=%s\nserial=%s\n' "$(date -u '+%Y-%m-%dT%H:%M:%SZ')" "${ANDROID_SERIAL:-emulator-5554}" > "$DIAG/device.txt"
adb devices -l >> "$DIAG/device.txt" 2>&1
adb -s "${ANDROID_SERIAL:-emulator-5554}" get-state | tee -a "$DIAG/device.txt"

test_filter="${NEXO_HOME_TEST_FILTER:-com.nexo.launcher.HomeNavigationTest}"
case "$test_filter" in
  ''|*[!A-Za-z0-9_.,#]*)
    echo "Invalid NEXO_HOME_TEST_FILTER: use only package/class/method names, commas, and # separators." >&2
    exit 2
    ;;
esac
printf 'instrumentation_filter=%s\n' "$test_filter" | tee -a "$DIAG/device.txt"

set +e
gradle connectedDebugAndroidTest --no-daemon \
  "-Pandroid.testInstrumentationRunnerArguments.class=$test_filter" \
  2>&1 | tee "$DIAG/gradle-connected-home-suite.log"
gradle_status=${PIPESTATUS[0]}
set -e
printf '%s\n' "$gradle_status" > "$DIAG/gradle-exit-code.txt"

results='app/build/outputs/androidTest-results/connected/debug'
if [[ -d "$results" ]]; then
  python3 - "$results" "$DIAG/junit-summary.txt" <<'PY'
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
  echo "Missing connected Android test results directory: $results" | tee "$DIAG/missing-results.txt" >&2
  exit 3
fi
exit "$gradle_status"
