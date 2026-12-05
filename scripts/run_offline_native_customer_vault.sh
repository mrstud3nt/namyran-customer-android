#!/usr/bin/env bash
set -euo pipefail

stable=0
for attempt in {1..25}; do
  adb shell cmd connectivity airplane-mode enable
  adb shell svc data disable
  adb shell cmd wifi set-wifi-enabled disabled
  airplane=$(adb shell settings get global airplane_mode_on | tr -d '\r')
  wifi=$(adb shell cmd wifi status | tr -d '\r' | sed -n '1p')
  active=$(adb shell dumpsys connectivity | tr -d '\r' | sed -nE 's/^[[:space:]]*Active default network: (.*)$/\1/p')
  if [[ "$airplane" == 1 && "$wifi" == "Wifi is disabled" && "$active" == none ]]; then
    stable=$((stable + 1))
    [[ $stable -lt 3 ]] || break
  else
    stable=0
  fi
  sleep 1
done
[[ $stable -eq 3 ]] || { echo "Emulator not isolated" >&2; exit 1; }

gradle --no-daemon --stacktrace -PnamyranEnvironment=production \
  -Pandroid.testInstrumentationRunnerArguments.class=ir.namyranservice.customer.OfflineNativeVaultStorageTest \
  :app:connectedDebugAndroidTest

python3 - <<'PY'
from pathlib import Path
import xml.etree.ElementTree as ET

expected = {
    "ir.namyranservice.customer.data.NativeCustomerSessionTest": {
        "exactWireShapeAndExpiryBoundsFailClosed",
        "ownerIsBoundAndRestartCrossesAbsoluteDeadlineWithoutRotation",
        "concurrentRefreshUsesOneRequestAndAtomicPersistedPair",
        "lostResponseAndRestartNeverReplayTheOldRefresh",
        "refusingStorageClearPreventsAnySingleUseRotation",
        "rotationDoesNotAcceptExtendedDeadlineOrReusedRefresh",
        "storingFreshPairFailureLeavesNoOldOrPartialPair",
    },
    "ir.namyranservice.customer.OfflineNativeVaultStorageTest": {
        "encryptedPairRestoresAndClearsAsOneRecord",
        "strictServerTimeParsesNestedOtpAndDirectRefreshOnly",
    },
}
seen = {cls: set() for cls in expected}
for location in ("app/build/test-results/testDebugUnitTest", "app/build/outputs/androidTest-results/connected"):
    for path in Path(location).rglob("*.xml"):
        for testcase in ET.parse(path).getroot().iter("testcase"):
            cls = testcase.get("classname")
            if cls not in seen:
                continue
            if any(child.tag in {"failure", "error", "skipped"} for child in testcase):
                raise SystemExit(f"Unsuccessful case: {cls}.{testcase.get('name')}")
            seen[cls].add(testcase.get("name"))
for cls, methods in expected.items():
    if seen[cls] != methods:
        raise SystemExit(f"{cls} passed {sorted(seen[cls])}; expected {sorted(methods)}")
    for method in sorted(methods):
        print(f"PASS: {cls}.{method}")
PY
