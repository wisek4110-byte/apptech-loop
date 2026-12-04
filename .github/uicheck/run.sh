#!/bin/bash
# 에뮬레이터에서 미션 순서 바꾸기를 해 보고, 튕기면 오류 기록을 남긴다
set -x
OUT=uicheck-out; mkdir -p $OUT
PKG=com.apptech.loop
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
python3 .github/uicheck/seed.py /tmp/apptech.xml
adb push /tmp/apptech.xml /data/local/tmp/apptech.xml
adb shell chmod 644 /data/local/tmp/apptech.xml
adb shell am force-stop $PKG
adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cp /data/local/tmp/apptech.xml shared_prefs/apptech.xml'"
adb shell "run-as $PKG ls -l shared_prefs"
adb logcat -c
adb shell am start -W -n $PKG/.MainActivity
sleep 4

dump() {
  adb shell rm -f /sdcard/ui.xml
  adb shell uiautomator dump /sdcard/ui.xml
  adb pull /sdcard/ui.xml $OUT/$1.xml >/dev/null
  echo "-- $1: content-desc"; grep -o 'content-desc="[^"]\+"' $OUT/$1.xml | sort | uniq -c | head -20
  echo "-- $1: text"; grep -o ' text="[^"]\+"' $OUT/$1.xml | head -40
}
alive() { adb shell pidof $PKG; }

SIZE=$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1); W=${SIZE%x*}; H=${SIZE#*x}; echo "screen $W x $H"
CX=$((W / 2))
# 목록이 보일 때까지 아래로 스크롤
for i in 1 2 3 4 5 6; do
  dump ui$i
  N=$(python3 .github/uicheck/handles.py $OUT/ui$i.xml | wc -l)
  [ "$N" -ge 3 ] && break
  adb shell input swipe $CX $((H * 75 / 100)) $CX $((H * 35 / 100)) 300; sleep 1
done
adb exec-out screencap -p > $OUT/before.png
python3 .github/uicheck/handles.py $OUT/ui$i.xml | tee $OUT/handles.txt
read X1 Y1 < <(sed -n 1p $OUT/handles.txt)
read X2 Y2 < <(sed -n 3p $OUT/handles.txt)
[ -z "$Y2" ] && read X2 Y2 < <(sed -n 2p $OUT/handles.txt)

echo "== 끌기 1: 첫 번째를 아래로"
adb shell input swipe $X1 $Y1 $X1 $((Y2 + 30)) 2000
sleep 3; echo "pid after drag1: $(alive)"
adb exec-out screencap -p > $OUT/after1.png
dump after1
H=$(python3 .github/uicheck/handles.py $OUT/after1.xml | head -1)
if [ -n "$H" ]; then
  read X Y <<< "$H"
  echo "== 끌기 2: 다시 위로"
  adb shell input swipe $X $((Y + 200)) $X $((Y - 20)) 2000 || true
fi
sleep 3; echo "pid after drag2: $(alive)"
echo "== 30초 대기 (주기적 다시 그리기)"
sleep 35; echo "pid after wait: $(alive)"
adb exec-out screencap -p > $OUT/after2.png
adb shell "run-as $PKG cat shared_prefs/apptech.xml" > $OUT/prefs-after.xml
adb logcat -d > $OUT/logcat.txt
echo "================ 오류 기록 ================"
grep -n -A40 "FATAL EXCEPTION" $OUT/logcat.txt || echo "FATAL 없음"
grep -n "AndroidRuntime\|ANR in\|apptech" $OUT/logcat.txt | head -40
exit 0
