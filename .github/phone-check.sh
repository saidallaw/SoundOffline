#!/bin/bash
# Installs the app on the emulator and uses it like a person would. Results go to shots/.
set -x
mkdir -p shots files
gradle assembleDebug --no-daemon -q || exit 1
APK=app/build/outputs/apk/debug/app-debug.apk
PKG=com.said.sma3ni; A=$PKG/com.said.soundoffline.MainActivity
adb install -r $APK || exit 1
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb logcat -c
n=0
shot() { n=$((n+1)); adb exec-out screencap -p > "shots/$n-$1.png"; dump; cp /tmp/u.txt "shots/$n-$1.txt"; }
dump() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml /tmp/u.xml >/dev/null 2>&1
  python3 - <<'P' > /tmp/u.txt
import re,html
x=open('/tmp/u.xml',encoding='utf8').read()
for t,d,b in re.findall(r'text="([^"]*)"[^>]*content-desc="([^"]*)"[^>]*bounds="([^"]*)"',x):
    if t or d: print(html.unescape(t or d).replace('\n',' ')+' @'+b)
P
}
# tap the last element whose text is exactly $1 (or contains it when $2=part)
tap() { dump; python3 - "$1" "$2" <<'P' > /tmp/xy
import re,sys
want,mode=sys.argv[1],sys.argv[2]; hit=None
for line in open('/tmp/u.txt',encoding='utf8'):
    t,b=line.rstrip('\n').rsplit(' @',1)
    if t==want or (mode in('part','firstpart') and want in t):
        if mode=='firstpart' and hit: continue
        hit=b
if hit:
    a=list(map(int,re.findall(r'\d+',hit))); print((a[0]+a[2])//2,(a[1]+a[3])//2)
P
  [ -s /tmp/xy ] && adb shell input tap $(cat /tmp/xy) && sleep 2 && return 0
  echo "NOT FOUND: $1"; return 1; }
files() { adb shell run-as $PKG ls files/audio 2>/dev/null | tr -d '\r' | grep -v '\.part$\|\.tmp$' | grep -c . ; }
waitnew() { # wait until a new finished file appears, or $1 seconds
  local before=$(files) i=0; echo "files before: $before"
  while [ $i -lt $1 ]; do sleep 5; i=$((i+5)); [ "$(files)" -gt "$before" ] && echo "NEW FILE after ${i}s" && return 0
    dump; grep -qE 'خطأ|مفيش|فشل|رفض|مش متاح|تحقق|مشكلة' /tmp/u.txt && { echo "ERROR SHOWN"; grep -E 'خطأ|مفيش|فشل|رفض|مش متاح|تحقق|مشكلة' /tmp/u.txt; return 1; }
  done; echo "TIMEOUT"; return 1; }
share() { adb shell am start -n $A -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT "'$1'"; sleep 5; }

adb shell am start -W -n $A; sleep 8; shot open

# 1) YouTube audio (19 s video)
share "https://www.youtube.com/watch?v=jNQXAC9IVRw"; shot yt-dialog
tap "تحميل"; waitnew 150; shot yt-audio-done

# 2) YouTube video 480p (needs joining picture + sound)
share "https://www.youtube.com/watch?v=aqz-KE-bpKQ"; tap "🎬 فيديو"; tap "480p"; shot yt-video-dialog
tap "تحميل"; waitnew 400; shot yt-video-done

# 3) SoundCloud from in-app search
tap "اقتراحات"; sleep 6; tap "ساوند كلاود"; sleep 3
tap "كتاب مسموع كامل" firstpart; adb shell input keyevent 123; for i in $(seq 30); do adb shell input keyevent 67; done
adb shell input text "ringtone"; adb shell input keyevent 66; sleep 15; shot sc-results
tap "تحميل"; waitnew 300; shot sc-done

# 4) play things
tap "مكتبتي"; sleep 2; shot library
tap "ringtone" part || tap "Me at the zoo" part; sleep 5; shot playing-audio
tap "🎬" part; sleep 3; tap "🎬 اعرض الفيديو"; sleep 6; shot video-screen
adb shell input keyevent 4; sleep 2; shot after-back

# what is on disk, and is the video file valid
adb shell run-as $PKG ls -l files/audio > shots/files.txt
for f in $(adb shell run-as $PKG ls files/audio | tr -d '\r'); do
  adb exec-out run-as $PKG cat files/audio/$f > files/$f
  ffprobe -v error -show_entries stream=codec_type,codec_name,width,height,duration -of compact files/$f >> shots/files.txt 2>&1
done
adb logcat -d > shots/logcat.txt
grep -A12 "Sma3ni" shots/logcat.txt > shots/app-errors.txt
grep -A30 "FATAL EXCEPTION" shots/logcat.txt > shots/crash.txt
exit 0
