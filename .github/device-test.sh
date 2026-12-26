#!/usr/bin/env bash
# Runs on an emulator: UI tests on the debug build, then a launch and scan check on the shrunk release build.
set -uo pipefail
mkdir -p shots
# The emulator's own System UI sometimes stalls and covers the app with a dialog. Freezes of ScamShield itself still fail the job below.
adb shell settings put global hide_error_dialogs 1
adb install -r out/ScamShield-debug.apk && adb install -r out/test.apk || exit 1
adb logcat -c
adb shell am instrument -w -r -e notClass com.scamshield.ai.LiveServerTest com.scamshield.ai.debug.test/androidx.test.runner.AndroidJUnitRunner | tee shots/instrument.txt | grep -E "^(OK|FAILURES|INSTRUMENTATION_STATUS: (test|stack)=|Tests run|There w|[0-9]+\) )|Error|Exception" | head -120
echo "--- app against the live server"
adb shell am instrument -w -r -e class com.scamshield.ai.LiveServerTest -e server http://10.0.2.2:8000 -e outbox http://10.0.2.2:8025 com.scamshield.ai.debug.test/androidx.test.runner.AndroidJUnitRunner | tee shots/live.txt | grep -E "^(OK|FAILURES|INSTRUMENTATION_STATUS: (test|stack)=|Tests run)|Error|Exception" | head -40
docker exec pg psql -U scamshield -c "select (select count(*) from users) users, (select count(*) from scan_records) scans, (select count(*) from community_reports) reports" | tee shots/live_db.txt; cp server.log shots/ 2>/dev/null
adb logcat -d -s AndroidRuntime:E > shots/crash.txt; adb logcat -d -s UITREE > shots/uitree.txt; adb logcat -d | grep -iE "scamshield|ActivityTaskManager" | tail -400 > shots/logcat.txt
adb pull /sdcard/Pictures shots/ui >/dev/null 2>&1
rc=0; grep -q "^OK (" shots/instrument.txt || rc=1; grep -q "^OK (1 test)" shots/live.txt || rc=1
adb uninstall com.scamshield.ai.debug >/dev/null
if adb install -r out/ScamShield-release.apk; then
  adb logcat -c; adb shell am start -W -n com.scamshield.ai/.MainActivity; sleep 8
  adb exec-out screencap -p > shots/release_launch.png
  # Code shrinking can break loading of rules, model or saved data, so run a whole scan here too, through the Share menu.
  tap() { local b; for _ in 1 2 3 4 5 6; do adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; b=$(adb shell cat /sdcard/u.xml | grep -oP "text=\"$1\"[^>]*?bounds=\"\K[^\"]+" | head -1); [ -n "$b" ] && break; sleep 2; done; [ -n "$b" ] || { echo "no '$1' on screen"; return 1; }; adb shell input tap $(echo "$b" | tr -c '0-9\n' ' ' | awk '{print int(($1+$3)/2), int(($2+$4)/2)}'); sleep 2; }
  tap Skip || { tap Wait; tap Skip; }
  adb shell "am start -W -n com.scamshield.ai/.MainActivity -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT 'Tahniah! Anda memenangi RM8,888. Bayar RM250 duit proses di http://shopee-hadiah.top/tuntut'"; sleep 4
  adb exec-out screencap -p > shots/release_shared.png; tap "Check it"; sleep 6; adb exec-out screencap -p > shots/release_scan.png
  adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; if adb shell cat /sdcard/u.xml | grep -q "Critical risk"; then echo "RELEASE SCAN OK"; else echo "release build did not finish a scan"; rc=1; fi
  adb shell pidof com.scamshield.ai || { echo "release build is not running"; rc=1; }
  adb logcat -d -s AndroidRuntime:E | tee shots/release_crash.txt | head -40; [ "$(grep -c FATAL shots/release_crash.txt)" = 0 ] || rc=1
else echo "release APK did not install (unsigned?)"; rc=1; fi
if adb logcat -d -b all | grep -E "ANR in com\.scamshield"; then echo "the app stopped responding"; rc=1; fi
exit $rc
