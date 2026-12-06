#!/usr/bin/env bash
set -euo pipefail

read_setting() {
  adb shell settings get global "$1" | tr -d '\r'
}

ensure_offline() {
  local stable=0 wifi_mode wifi_state default_network
  adb shell svc data disable || return 1
  for attempt in {1..25}; do
    wifi_mode=$(read_setting wifi_on)
    wifi_state=$(adb shell cmd wifi status | tr -d '\r' | sed -n '1p')
    default_network=$(adb shell dumpsys connectivity | tr -d '\r' | sed -nE 's/^[[:space:]]*Active default network: (.*)$/\1/p')
    # Test the active route, not the legacy mobile_data preference (which may be per subscription).
    # AOSP WIFI_ON=2 means Wi-Fi enabled in airplane mode, not offline.
    if [[ "$(read_setting airplane_mode_on)" == 1 && "$default_network" == none \
       && ( "$wifi_mode" == 0 || "$wifi_mode" == 3 ) && "$wifi_state" == "Wifi is disabled" ]]; then
      stable=$((stable + 1))
      if [[ "$stable" == 3 ]]; then return 0; fi
    else
      stable=0
      if [[ "$(read_setting airplane_mode_on)" != 1 ]]; then adb shell cmd connectivity airplane-mode enable; fi
      adb shell svc data disable
      adb shell cmd wifi set-wifi-enabled disabled
    fi
    sleep 1
  done
  printf 'Emulator isolation did not settle: airplane=%s wifi_on=%s default_network=%s wifi_status=%s\n' \
    "$(read_setting airplane_mode_on)" "$(read_setting wifi_on)" "${default_network:-missing}" "$wifi_state" >&2
  return 1
}

reports=app/build/outputs/androidTest-results/connected
run_class() {
  local name=$1
  local output="offline-smoke-results/$name"
  mkdir -p "$output"
  rm -rf "$reports"
  local gradle_status=0
  ensure_offline || return 1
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
run_class OfflineRecipientSmokeTest || result=1
run_class OfflineCostReviewSmokeTest || result=1

python3 - <<'PY'
from pathlib import Path
import xml.etree.ElementTree as ET

expected = {
    "OfflineCostReviewSmokeTest": {"requiresExplicitConfirmationAndBuildsOnlyBoundDecision"},
    "OfflineLoginSmokeTest": {"googleFailureLeavesSmsLoginUsable"},
    "OfflineTrackingSmokeTest": {"trackingShowsVerifiedStatusesAndHandlesCancellation"},
    "OfflineRecipientSmokeTest": {"selfAndOtherFormReviewAndIntakeStaySeparate", "confirmedServiceCityIsSeparateFromAddressInJsonAndMultipart"},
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
                detail = (problem.get("message") or (problem.text or "").strip().partition("\n")[0]).strip()
                print(f"{problem.tag.upper()}: {suite}.{testcase.get('name')}: {detail[:400]}")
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
