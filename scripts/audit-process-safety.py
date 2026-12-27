from pathlib import Path
import re
workspace = Path.cwd()
if not (workspace / 'app/src/main').exists():
    workspace = workspace / 'scratch/audit_repo/matiascaggiano740-sudo-nexo-0e5fdeb'
root = workspace / 'app/src/main'
manifest = (root / 'AndroidManifest.xml').read_text()
for permission in ('KILL_BACKGROUND_PROCESSES', 'PACKAGE_USAGE_STATS', 'BIND_ACCESSIBILITY_SERVICE'):
    assert permission not in manifest, f'forbidden permission {permission}'
files = list((root / 'java').rglob('*.kt'))
texts = {p: p.read_text() for p in files}
for token in ('killBackgroundProcesses(', 'forceStopPackage(', 'clearApplicationUserData(', 'finishAndRemoveTask(', 'removeTask(', 'Runtime.getRuntime().exec(', 'ProcessBuilder('):
    hits = [str(p) for p, text in texts.items() if token in text]
    assert not hits, f'forbidden runtime API {token}: {hits}'
for p, text in texts.items():
    for token in ('Process.killProcess(', 'System.exit(', 'exitProcess('):
        if token in text and p.name != 'CrashRecovery.kt':
            raise AssertionError(f'process termination outside own fatal handler: {p}: {token}')
recovery = texts[root / 'java/com/nexo/launcher/CrashRecovery.kt']
assert 'Process.killProcess(Process.myPid())' in recovery
apps = texts[root / 'java/com/nexo/launcher/Apps.kt']
bridge = texts[root / 'java/com/nexo/launcher/DrawerRecents.kt']
assert 'getLaunchIntentForPackage(pkg)' in apps
# Package intents must not be made destructive by the launcher factory or launch bridge.
assert 'FLAG_ACTIVITY_CLEAR_TASK' not in apps
assert 'FLAG_ACTIVITY_CLEAR_TOP' not in apps
helper_start = bridge.index('internal fun launchIntentPreservesExistingTask(')
launch_start = bridge.index('internal fun launchAppFromNexo(')
helper = bridge[helper_start:launch_start]
launch_body = bridge[launch_start:]
assert 'FLAG_ACTIVITY_CLEAR_TASK == 0' in helper
assert 'FLAG_ACTIVITY_CLEAR_TOP == 0' in helper
assert 'context.startActivity(app.intent)' in launch_body
assert 'launchIntentPreservesExistingTask(app.intent)' in launch_body
assert 'FLAG_ACTIVITY_CLEAR_TASK' not in launch_body
assert 'FLAG_ACTIVITY_CLEAR_TOP' not in launch_body
print('NEXO process-safety static audit passed')
