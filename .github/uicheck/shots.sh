#!/bin/bash
# 화면을 찍어서 기록에 base64로 남긴다 (사람이 UI를 점검하기 위한 것)
OUT=uishots; mkdir -p $OUT
PKG=com.apptech.loop
adb install -r app/build/outputs/apk/debug/app-debug.apk >/dev/null
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
EXTRA=1 MIX=1 python3 .github/uicheck/seed.py /tmp/apptech.xml
adb push /tmp/apptech.xml /data/local/tmp/apptech.xml >/dev/null
adb shell chmod 644 /data/local/tmp/apptech.xml
adb shell am force-stop $PKG
adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cp /data/local/tmp/apptech.xml shared_prefs/apptech.xml'"
SIZE=$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1); W=${SIZE%x*}; H=${SIZE#*x}; echo "screen $W x $H"
CX=$((W / 2))
shot() { adb exec-out screencap -p > $OUT/$1.png; }
emit() {
  for f in $OUT/*.png; do
    python3 - "$f" <<'PY'
import base64, sys, zlib
f = sys.argv[1]
b = base64.b64encode(open(f, "rb").read()).decode()
print("=====IMG %s %d=====" % (f.split("/")[-1], len(b)))
for i in range(0, len(b), 3000): print("IMGLINE " + b[i:i+3000])
print("=====END=====")
PY
  done
}
scrollshots() { # $1 이름, $2 장 수
  for k in 1 2 3 4 5 6; do adb shell input swipe $CX $((H * 25 / 100)) $CX $((H * 85 / 100)) 150; done
  sleep 1; shot ${1}_1
  for k in $(seq 2 $2); do adb shell input swipe $CX $((H * 80 / 100)) $CX $((H * 22 / 100)) 400; sleep 1; shot ${1}_$k; done
}
adb logcat -c
adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 4
scrollshots main 9
adb shell am start -W -n $PKG/.LaunchActivity -a com.apptech.loop.NEXT >/dev/null; sleep 3
shot popup_1
adb shell input keyevent KEYCODE_BACK; sleep 1
adb shell am start -W -n $PKG/.EditActivity --es mission_id m00 >/dev/null; sleep 3
scrollshots edit_hourly 6
adb shell input keyevent KEYCODE_BACK; sleep 1
adb shell am start -W -n $PKG/.EditActivity --es mission_id m11 >/dev/null; sleep 3
scrollshots edit_urgent 7
adb shell input keyevent KEYCODE_BACK; sleep 1
adb shell am start -W -n $PKG/.EditActivity --es mission_id m14 >/dev/null; sleep 3
scrollshots edit_raffle 8
adb shell input keyevent KEYCODE_BACK; sleep 1
adb shell am start -W -n $PKG/.EditActivity --es mission_id m15 >/dev/null; sleep 3
scrollshots edit_single 8
adb shell input keyevent KEYCODE_BACK; sleep 1
adb shell am start -W -n $PKG/.EditActivity >/dev/null; sleep 3
shot edit_new_1
adb shell input keyevent KEYCODE_BACK; sleep 1
adb shell cmd uimode night yes; sleep 2
adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 3
for k in 1 2 3 4 5 6; do adb shell input swipe $CX $((H * 25 / 100)) $CX $((H * 85 / 100)) 150; done; sleep 1
shot dark_main_1
adb shell cmd uimode night no
adb logcat -d | grep -A30 "FATAL EXCEPTION" || echo "FATAL 없음"
emit
exit 0
