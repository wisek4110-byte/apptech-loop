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
order() { adb shell "run-as $PKG cat shared_prefs/apptech.xml" | grep -o '&quot;title&quot;:&quot;[^&]*' | sed 's/&quot;title&quot;:&quot;//' | tr '\n' '|'; echo; }
echo "처음 순서: $(order)"
# 목록이 보일 때까지 아래로 스크롤
for i in $(seq 1 12); do
  dump ui$i
  N=$(python3 .github/uicheck/handles.py $OUT/ui$i.xml | wc -l)
  [ "$N" -ge 3 ] && break
  adb shell input swipe $CX $((H * 75 / 100)) $CX $((H * 35 / 100)) 300; sleep 1
done
drag() { # $1 설명, 손잡이 번호 from, to
  dump d$2
  python3 .github/uicheck/handles.py $OUT/d$2.xml > $OUT/h.txt
  read X1 Y1 < <(sed -n "$2p" $OUT/h.txt)
  read X2 Y2 < <(sed -n "$3p" $OUT/h.txt)
  if [ -z "$Y1" ] || [ -z "$Y2" ]; then echo "손잡이 못 찾음 ($1)"; return; fi
  echo "== 끌기: $1 ($Y1 -> $Y2)"
  adb shell input swipe $X1 $Y1 $X2 $((Y2 + ( Y2 > Y1 ? 25 : -25 ))) 1800
  sleep 3
  echo "pid: $(alive) / 순서: $(order)"
}
drag "첫째를 셋째 자리로" 1 3
drag "셋째를 첫째 자리로" 3 1
drag "둘째를 넷째로" 2 4
drag "넷째를 둘째로" 4 2
# 맨 아래까지 스크롤해서 끝쪽도
adb shell input swipe $CX $((H * 80 / 100)) $CX $((H * 20 / 100)) 300; sleep 1
adb shell input swipe $CX $((H * 80 / 100)) $CX $((H * 20 / 100)) 300; sleep 1
drag "아래쪽 1→2" 1 2
drag "아래쪽 2→1" 2 1
adb exec-out screencap -p > $OUT/after1.png
# 맨 위로 올려서 카드 버튼 눌러 보기
for k in 1 2 3 4 5 6; do adb shell input swipe $CX $((H * 25 / 100)) $CX $((H * 85 / 100)) 200; done
sleep 1
tap() { # 글자가 $1 로 시작하는 버튼 누르기 (맨 위부터 아래로 스크롤하며 찾기)
  for k in 1 2 3 4 5 6; do adb shell input swipe $CX $((H * 25 / 100)) $CX $((H * 85 / 100)) 150; done
  for k in 1 2 3 4 5 6 7 8 9 10 11 12; do
    dump t
    P=$(python3 .github/uicheck/find.py $OUT/t.xml "$1")
    if [ -n "$P" ]; then read X Y <<< "$P"; echo "== 누름: $1 ($X,$Y)"; adb shell input tap $X $Y; sleep 2; echo "pid: $(alive)"; return; fi
    adb shell input swipe $CX $((H * 70 / 100)) $CX $((H * 40 / 100)) 300; sleep 1
  done
  echo "못 찾음: $1"
}
tap "나중에"
tap "나중에"
tap "머니사다리"
tap "나머지는 나중에"
tap "냉장고 선물 했어요"
tap "미리 ✓"
tap "되돌리기"
tap "+1"
echo "== 30초 대기 (주기적 다시 그리기)"
sleep 35; echo "pid after wait: $(alive)"
adb exec-out screencap -p > $OUT/after2.png
adb shell "run-as $PKG cat shared_prefs/apptech.xml" > $OUT/prefs-after.xml
adb logcat -d > $OUT/logcat.txt
echo "================ 오류 기록 ================"
grep -n -A40 "FATAL EXCEPTION" $OUT/logcat.txt || echo "FATAL 없음"
grep -n "AndroidRuntime\|ANR in\|apptech" $OUT/logcat.txt | head -40
exit 0
