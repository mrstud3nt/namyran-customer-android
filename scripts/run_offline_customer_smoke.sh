#!/usr/bin/env bash
set -euo pipefail

adb shell cmd connectivity airplane-mode enable
adb shell svc wifi disable
adb shell svc data disable
test "$(adb shell settings get global airplane_mode_on | tr -d '\r')" = 1
test "$(adb shell settings get global wifi_on | tr -d '\r')" = 0

reports=app/build/outputs/androidTest-results/connected
run_class() {
  local name=$1
  local output="offline-smoke-results/$name"
  mkdir -p "$output"
  rm -rf "$reports"
  local gradle_status=0
  gradle --no-daemon --stacktrace -PnamyranEnvironment=production \
    "-Pandroid.testInstrumentationRunnerArguments.class=ir.namyranservice.customer.$name" \
    :app:connectedDebugAndroidTest || gradle_status=$?
  if [[ -d "$reports" ]]; then cp -a "$reports/." "$output/" || return 1; fi
  return "$gradle_status"
}
result=0
run_class OfflineLoginSmokeTest || result=1
run_class AttachmentStoreTest || result=1
run_class OfflineTrackingSmokeTest || result=1

python3 - <<'PY'
from pathlib import Path
import xml.etree.ElementTree as ET

expected = {
    "OfflineLoginSmokeTest": {"googleFailureLeavesSmsLoginUsable"},
    "OfflineTrackingSmokeTest": {"trackingShowsVerifiedStatusesAndHandlesCancellation"},
    "AttachmentStoreTest": {"encryptedCopySurvivesOriginalRemovalAndRejectsTampering",
                            "rejectsOversizeAndDisguisedFiles"},
}
failed = False
for suite, wanted in expected.items():
    seen = set()
    for path in (Path("offline-smoke-results") / suite).rglob("*.xml"):
        for testcase in ET.parse(path).getroot().iter("testcase"):
            if testcase.get("classname") != "ir.namyranservice.customer." + suite:
                print(f"Unexpected test class in {suite}")
                failed = True
                continue
            problem = next((child for child in testcase if child.tag in {"failure", "error", "skipped"}), None)
            if problem is not None:
                print(f"{problem.tag.upper()}: {suite}.{testcase.get('name')}: {problem.get('message', '')[:400]}")
                failed = True
                continue
            seen.add(testcase.get("name"))
    if seen != wanted:
        print(f"{suite} passed {sorted(seen)}, expected {sorted(wanted)}")
        failed = True
    for case in sorted(seen):
        print(f"PASS: {suite}.{case}")
if failed:
    raise SystemExit(1)
PY
exit "$result"
