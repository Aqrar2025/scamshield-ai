#!/usr/bin/env bash
# Runs on an emulator: UI tests on the debug build, then a launch and scan check on the shrunk release build.
set -uo pipefail
mkdir -p shots
# The emulator's own System UI sometimes stalls and covers the app with a dialog. Freezes of ScamShield itself still fail the job below.
adb shell settings put global hide_error_dialogs 1
adb install -r out/ScamShield-debug.apk && adb install -r out/test.apk || exit 1
adb shell pm grant com.scamshield.ai.debug android.permission.POST_NOTIFICATIONS   # otherwise Android's own question covers the app
# "Boot completed" comes before the phone is really usable. Wait for the status bar, then keep the screen on.
adb logcat -G 16M; adb shell svc power stayon true; adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard
for _ in $(seq 40); do adb shell dumpsys window windows | grep -q "StatusBar" && adb shell dumpsys window | grep -E "mCurrentFocus" | grep -qi launcher && break; sleep 3; done; adb shell dumpsys window | grep mCurrentFocus; sleep 10
adb logcat -c
# A frozen test must not eat the whole job: after 20 minutes, note what every thread of the app was doing, then go on to the logs.
( sleep 1200; P=$(adb shell pidof com.scamshield.ai.debug); [ -n "$P" ] && adb shell run-as com.scamshield.ai.debug kill -3 $P; sleep 5; adb logcat -d > shots/frozen.txt; adb exec-out screencap -p > shots/frozen.png; adb shell am force-stop com.scamshield.ai.debug ) >/dev/null 2>&1 & WATCH=$!
timeout 1230 adb shell am instrument -w -r -e notClass com.scamshield.ai.LiveServerTest com.scamshield.ai.debug.test/androidx.test.runner.AndroidJUnitRunner | tee shots/instrument.txt | grep -E "^(OK|FAILURES|INSTRUMENTATION_STATUS: (test|stack)=|Tests run|There w|[0-9]+\) )|Error|Exception" | head -120
kill $WATCH 2>/dev/null
echo "--- live protection in the background"
# Ending the UI tests stops the app, so open it once: it must switch protection back on by itself, then keep running behind other apps.
adb shell am start -W -n com.scamshield.ai.debug/com.scamshield.ai.MainActivity >/dev/null; sleep 8; adb shell input keyevent KEYCODE_HOME; sleep 2
adb shell cmd notification allow_listener com.scamshield.ai.debug/com.scamshield.ai.guard.MessageGuard; sleep 3
adb shell "cmd notification post -S messaging --conversation 'Ali' --message 'Ali:Jom makan malam ni pukul 8, saya tunggu di kedai biasa' calm 'x'" >/dev/null; sleep 2
adb shell "cmd notification post -S messaging --conversation 'Hadiah' --message 'Hadiah:Tahniah! Anda memenangi RM8,888. Bayar RM250 duit proses di http://shopee-hadiah.top/tuntut' scam 'x'" >/dev/null; sleep 5
[ -f out/ScamShield-release.apk ] && adb install -r out/ScamShield-release.apk >/dev/null; sleep 6   # any app installed by cable counts as from outside a shop
adb shell dumpsys notification --noredact > shots/notifications.txt; adb shell cmd statusbar expand-notifications; sleep 2; adb exec-out screencap -p > shots/ui_live_warnings.png; adb shell cmd statusbar collapse
live=0; n=$(grep -c "android.title=String (Possible scam in" shots/notifications.txt); echo "message warnings: $n"; [ "$n" -ge 1 ] || live=1
grep -q "was installed from outside an app store" shots/notifications.txt && echo "new app warning: yes" || { echo "new app warning: NO"; live=1; }
grep -q "Live protection is on" shots/notifications.txt && echo "permanent notice: yes" || { echo "permanent notice: NO"; live=1; }
adb shell am start -W -n com.scamshield.ai.debug/com.scamshield.ai.MainActivity >/dev/null; sleep 4; adb exec-out screencap -p > shots/ui_after_warnings.png
adb uninstall com.scamshield.ai >/dev/null
echo "--- app against the live server"
adb shell am instrument -w -r -e class com.scamshield.ai.LiveServerTest -e server http://10.0.2.2:8000 com.scamshield.ai.debug.test/androidx.test.runner.AndroidJUnitRunner | tee shots/live.txt | grep -E "^(OK|FAILURES|INSTRUMENTATION_STATUS: (test|stack)=|Tests run)|Error|Exception" | head -40
docker exec pg psql -U scamshield -c "select (select count(*) from community_reports) reports_left, (select count(*) from information_schema.tables where table_schema='public') tables" | tee shots/live_db.txt; cp server.log shots/ 2>/dev/null
adb logcat -d -s AndroidRuntime:E > shots/crash.txt; adb logcat -d -s UITREE > shots/uitree.txt; adb logcat -d | grep -iE "scamshield|ActivityTaskManager" | tail -400 > shots/logcat.txt
adb pull /sdcard/Pictures shots/ui >/dev/null 2>&1
adb exec-out run-as com.scamshield.ai.debug cat files/widget.png > shots/ui/42_widget.png 2>/dev/null
rc=$live; grep -q "^OK (" shots/instrument.txt || rc=1; grep -q "^OK (1 test)" shots/live.txt || rc=1
adb uninstall com.scamshield.ai.debug >/dev/null
tap() { local b; for _ in 1 2 3 4 5 6; do adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; b=$(adb shell cat /sdcard/u.xml | grep -oP "text=\"$1\"[^>]*?bounds=\"\K[^\"]+" | head -1); [ -n "$b" ] && break; sleep 2; done; [ -n "$b" ] || { echo "no '$1' on screen"; return 1; }; adb shell input tap $(echo "$b" | tr -c '0-9\n' ' ' | awk '{print int(($1+$3)/2), int(($2+$4)/2)}'); sleep 2; }
if [ -f old/ScamShield-release.apk ]; then
  echo "--- upgrade from version 1"; adb install -r old/ScamShield-release.apk; adb shell am start -W -n com.scamshield.ai/.MainActivity >/dev/null; sleep 8; tap Skip || { tap Wait; tap Skip; }
fi
if adb install -r out/ScamShield-release.apk; then
  adb shell pm grant com.scamshield.ai android.permission.POST_NOTIFICATIONS
  adb logcat -c; adb shell am start -W -n com.scamshield.ai/.MainActivity; sleep 8
  adb exec-out screencap -p > shots/release_launch.png
  tap Accept || { tap Wait; tap Accept || { echo "no terms on first start of version 2"; rc=1; }; }; sleep 3
  [ -f old/ScamShield-release.apk ] || tap Skip
  adb exec-out screencap -p > shots/release_home.png
  # Code shrinking can break loading of rules, model or saved data, so run a whole scan here too, through the Share menu.
  adb shell "am start -W -n com.scamshield.ai/.MainActivity -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT 'Tahniah! Anda memenangi RM8,888. Bayar RM250 duit proses di http://shopee-hadiah.top/tuntut'"; sleep 4
  adb exec-out screencap -p > shots/release_shared.png; tap "Check it"; sleep 6; adb exec-out screencap -p > shots/release_scan.png
  adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; if adb shell cat /sdcard/u.xml | grep -q "Critical risk"; then echo "RELEASE SCAN OK"; else echo "release build did not finish a scan"; rc=1; fi
  adb shell pidof com.scamshield.ai || { echo "release build is not running"; rc=1; }
  adb logcat -d -s AndroidRuntime:E | tee shots/release_crash.txt | head -40; [ "$(grep -c FATAL shots/release_crash.txt)" = 0 ] || rc=1
else echo "release APK did not install (unsigned?)"; rc=1; fi
if adb logcat -d -b all | grep -E "ANR in com\.scamshield"; then echo "the app stopped responding"; rc=1; fi
exit $rc
