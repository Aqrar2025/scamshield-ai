#!/usr/bin/env bash
# Runs on an emulator: UI tests on the debug build, then a launch and scan check on the shrunk release build.
set -uo pipefail
mkdir -p shots
adb install -r out/ScamShield-debug.apk && adb install -r out/test.apk || exit 1
adb logcat -c
adb shell am instrument -w -r com.scamshield.ai.debug.test/androidx.test.runner.AndroidJUnitRunner | tee shots/instrument.txt | grep -E "^(OK|FAILURES|INSTRUMENTATION_STATUS: (test|stack)=|Tests run|There w|[0-9]+\) )|Error|Exception" | head -120
adb logcat -d -s AndroidRuntime:E > shots/crash.txt
adb pull /sdcard/Pictures shots/ui >/dev/null 2>&1
rc=0; grep -q "^OK (" shots/instrument.txt || rc=1
adb uninstall com.scamshield.ai.debug >/dev/null
if adb install -r out/ScamShield-release.apk; then
  adb logcat -c; adb shell am start -W -n com.scamshield.ai/.MainActivity; sleep 8
  adb exec-out screencap -p > shots/release_launch.png
  adb shell pidof com.scamshield.ai || { echo "release build is not running"; rc=1; }
  adb logcat -d -s AndroidRuntime:E | tee shots/release_crash.txt | head -40; [ "$(grep -c FATAL shots/release_crash.txt)" = 0 ] || rc=1
else echo "release APK did not install (unsigned?)"; rc=1; fi
exit $rc
