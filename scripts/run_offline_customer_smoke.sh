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
  gradle --no-daemon --stacktrace -PnamyranEnvironment=production \
    "-Pandroid.testInstrumentationRunnerArguments.class=ir.namyranservice.customer.$name" \
    :app:connectedDebugAndroidTest
  cp -a "$reports/." "$output/"
}
run_class OfflineLoginSmokeTest
run_class AttachmentStoreTest

python3 - <<'PY'
from pathlib import Path
import xml.etree.ElementTree as ET

expected = {
    "OfflineLoginSmokeTest": {"googleFailureLeavesSmsLoginUsable"},
    "AttachmentStoreTest": {"encryptedCopySurvivesOriginalRemovalAndRejectsTampering",
                            "rejectsOversizeAndDisguisedFiles"},
}
for suite, wanted in expected.items():
    seen = set()
    for path in (Path("offline-smoke-results") / suite).rglob("*.xml"):
        for testcase in ET.parse(path).getroot().iter("testcase"):
            if testcase.get("classname") != "ir.namyranservice.customer." + suite:
                raise SystemExit(f"Unexpected test class in {suite}")
            if any(child.tag in {"failure", "error", "skipped"} for child in testcase):
                raise SystemExit(f"Unsuccessful case: {testcase.get('name')}")
            seen.add(testcase.get("name"))
    if seen != wanted:
        raise SystemExit(f"{suite} cases were {sorted(seen)}, expected {sorted(wanted)}")
    for case in sorted(seen):
        print(f"PASS: {suite}.{case}")
PY
