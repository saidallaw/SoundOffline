#!/bin/bash
# Runs the on-device tests, then opens the app and takes pictures of it.
mkdir -p shots
gradle connectedDebugAndroidTest --no-daemon; R=$?
adb install -r app/build/outputs/apk/debug/app-debug.apk
A=com.said.sma3ni/com.said.soundoffline.MainActivity
adb shell pm grant com.said.sma3ni android.permission.POST_NOTIFICATIONS
adb logcat -c
adb shell am start -W -n $A
sleep 12; adb exec-out screencap -p > shots/1-open.png
adb shell am start -n $A -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT "https://www.youtube.com/watch?v=aqz-KE-bpKQ"
sleep 4; adb exec-out screencap -p > shots/2-dialog.png
adb logcat -d > shots/logcat.txt
grep -A25 "FATAL EXCEPTION" shots/logcat.txt && exit 1
exit $R
