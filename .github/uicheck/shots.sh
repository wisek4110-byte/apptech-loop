#!/bin/bash
# 화면을 찍어서 기록에 base64로 남긴다 (사람이 UI를 점검하기 위한 것)
OUT=uishots; mkdir -p $OUT
PKG=com.apptech.loop
adb install -r app/build/outputs/apk/debug/app-debug.apk >/dev/null
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
adb shell settings put global hide_error_dialogs 1 || true # 에뮬레이터의 '응답 없음' 창이 화면을 가리지 않게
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
seedonly() {
  ONLY=$1 EXTRA=1 MIX=1 python3 .github/uicheck/seed.py /tmp/apptech-only.xml
  adb push /tmp/apptech-only.xml /data/local/tmp/apptech.xml >/dev/null
  adb shell chmod 644 /data/local/tmp/apptech.xml
  adb shell am force-stop $PKG
  adb shell "run-as $PKG sh -c 'cp /data/local/tmp/apptech.xml shared_prefs/apptech.xml'"
}
findxy() { # 마지막으로 받은 화면 구조에서 $1 글자가 들어간 곳의 가운데 좌표 ($2=exact 면 글자가 똑같은 것만)
  python3 - "$1" "$2" <<'PY'
import re, sys
try:
    x = open("/tmp/ui.xml", encoding="utf-8").read()
except Exception:
    sys.exit(0)
for m in re.finditer(r'text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x):
    if (m.group(1) == sys.argv[1]) if sys.argv[2] == "exact" else (sys.argv[1] in m.group(1)):
        a, b, c, d = map(int, m.groups()[1:])
        print((a + c) // 2, (b + d) // 2)
        break
PY
}
dumpui() {
  rm -f /tmp/ui.xml
  adb shell uiautomator dump /sdcard/ui.xml 2>&1 | grep -v "dumped to" || true
  adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
}
clearanr() { # 에뮬레이터의 '응답 없음' 시스템 창이 화면을 가리면 '기다리기'를 눌러 닫는다
  dumpui
  W8=$(findxy "Wait")
  if [ -n "$W8" ] && grep -q "responding" /tmp/ui.xml; then echo "시스템 응답 없음 창 닫음"; adb shell input tap $W8; sleep 2; fi
}
taptext() { # 화면에서 $1 글자가 들어간 곳의 가운데를 누른다 ($2=exact 면 글자가 똑같은 것)
  XY=""
  for try in 1 2 3; do
    dumpui
    XY=$(findxy "$1" "$2")
    [ -n "$XY" ] && break
    clearanr; sleep 1
  done
  echo "tap '$1' at $XY"
  [ -n "$XY" ] && adb shell input tap $XY
}
adb logcat -c
adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 4
clearanr
if [ "$SHOT_SET" = limit ]; then # 하루 횟수 · 아이콘 · 빈 화면만 빠르게
  scrollshots main 5
  adb shell am start -W -n $PKG/.MainActivity --ei tab 1 >/dev/null; sleep 2; shot missions_1
  adb shell am start -W -n $PKG/.MainActivity --ei tab 2 >/dev/null; sleep 2; shot settings_1
  seedonly m13
  adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 3; clearanr; shot limit_1
  taptext "오늘 3번 다 했어요"; sleep 2; shot limit_2
  adb shell dumpsys notification --noredact | grep -c "pkg=$PKG" || true
  taptext "되돌리기" exact; sleep 2; shot limit_3
  adb shell am start -W -n $PKG/.EditActivity --es mission_id m13 >/dev/null; sleep 3; shot limit_edit_1
  adb shell input swipe $CX $((H * 80 / 100)) $CX $((H * 22 / 100)) 400; sleep 1; shot limit_edit_2
  adb shell input keyevent KEYCODE_BACK; sleep 1
  seedonly m19,m13
  adb shell cmd uimode night yes; sleep 2
  adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 3; shot dark_1
  adb shell am start -W -n $PKG/.LaunchActivity -a com.apptech.loop.NEXT >/dev/null; sleep 3; shot dark_popup
  adb shell input keyevent KEYCODE_BACK; adb shell cmd uimode night no; sleep 2
  adb shell input keyevent KEYCODE_HOME; sleep 1
  adb shell cmd statusbar expand-notifications; sleep 2; shot noti; adb shell cmd statusbar collapse; sleep 1
  adb shell input swipe $CX $((H * 80 / 100)) $CX $((H * 20 / 100)) 200; sleep 3; shot launcher
  adb logcat -d | grep -A30 "FATAL EXCEPTION" || echo "FATAL 없음"
  emit; exit 0
fi
if [ "$SHOT_SET" = time ]; then # 시각·숫자 휠: 돌리기 · 두 번 눌러 입력 · 반영되는지 / 할 일이 없을 때 그림
  FAIL=0
  adb shell settings put secure show_ime_with_hard_keyboard 1
  wheels() { python3 - <<'PY'
import re
x = open("/tmp/ui.xml", encoding="utf-8").read()
for m in re.finditer(r'<node [^>]*class="android.widget.NumberPicker"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x):
    a, b, c, d = map(int, m.groups()); print((a + c) // 2, (b + d) // 2)
PY
  }
  has() { dumpui; if grep -qF "$1" /tmp/ui.xml; then echo "ok   $2: $1"; else echo "FAIL $2: '$1' 없음"; FAIL=1; fi; }
  ime() { adb shell dumpsys input_method | grep -q "mInputShown=true"; }
  twice() { # 두 번 누르기 (에뮬레이터가 느리면 간격이 벌어지므로 몇 번 다시)
    for t in 1 2 3 4 5 6; do
      adb shell "input tap $1 $2 & sleep 0.12; input tap $1 $2; wait"; sleep 2
      ime && { echo "ok   두 번 눌러 입력 열림 ($t번째)"; return; }
    done
    echo "FAIL 두 번 눌러도 입력이 안 열림"; FAIL=1
  }
  seedonly m12
  adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 3; clearanr; shot empty_light
  adb shell cmd uimode night yes; sleep 3; shot empty_dark; adb shell cmd uimode night no; sleep 2
  seedonly m18 # 하루 한 번 00:01
  adb shell am start -W -n $PKG/.EditActivity --es mission_id m18 >/dev/null; sleep 3; clearanr
  taptext "00:01부터"; sleep 2; shot time_1
  has "오전 12:01" "처음 값"
  read HX HY < <(wheels | sed -n 1p); read MX MY < <(wheels | sed -n 2p); echo "휠: 시 $HX,$HY 분 $MX,$MY"
  adb shell input tap $HX $HY; sleep 1
  if ime; then echo "FAIL 한 번 눌렀는데 키보드가 나옴"; FAIL=1; else echo "ok   한 번 누르면 키보드 안 나옴"; fi
  adb shell input swipe $HX $HY $HX $((HY - 300)) 600; sleep 2; shot time_2
  dumpui; echo "돌린 뒤: $(grep -oE '오(전|후) [0-9]+:[0-9]+' /tmp/ui.xml | head -1)"
  grep -q "오전 12:01" /tmp/ui.xml && { echo "FAIL 돌려도 안 바뀜"; FAIL=1; }
  twice $HX $HY; shot time_3
  adb shell input text 18; sleep 2; shot time_4  # 시 18 → 분으로 넘어감
  adb shell input text 45; sleep 1; shot time_5
  has "오후 6:45" "입력한 시각"
  taptext "확인" exact; sleep 2
  has "18:45부터" "편집 화면에 반영"; shot time_6
  taptext "18:45부터"; sleep 2; dumpui
  read MX MY < <(wheels | sed -n 2p); twice $MX $MY
  adb shell input text 99; sleep 1; has "오후 6:09" "59 넘는 분은 막음 (9까지만)"
  taptext "취소" exact; sleep 2; has "18:45부터" "취소하면 그대로"
  adb shell cmd uimode night yes; sleep 3
  adb shell am start -W -n $PKG/.MainActivity --ei tab 2 >/dev/null; sleep 2
  adb shell am start -W -n $PKG/.EditActivity --es mission_id m18 >/dev/null; sleep 3
  taptext "00:01부터"; sleep 2; shot time_dark
  dumpui; read HX HY < <(wheels | sed -n 1p); twice $HX $HY; shot time_dark_edit
  adb shell am force-stop $PKG; adb shell cmd uimode night no; sleep 2
  adb shell am start -W -n $PKG/.EditActivity --es mission_id m18 >/dev/null; sleep 3
  adb shell input swipe $CX $((H * 70 / 100)) $CX $((H * 45 / 100)) 400; sleep 1
  taptext "다시 알림 끔"; sleep 2; dumpui; read NX NY < <(wheels | sed -n 1p); twice $NX $NY
  adb shell input text 45; sleep 1; shot number_1
  taptext "확인" exact; sleep 2; has "45분마다 다시 알림" "숫자 휠 반영"
  adb logcat -d | grep -A30 "FATAL EXCEPTION" && FAIL=1 || echo "FATAL 없음"
  emit; exit $FAIL
fi
scrollshots main 5
adb shell am start -W -n $PKG/.MainActivity --ei tab 1 >/dev/null; sleep 3
scrollshots missions 7
adb shell am start -W -n $PKG/.MainActivity --ei tab 2 >/dev/null; sleep 3
scrollshots settings 4
adb shell am start -W -n $PKG/.LaunchActivity -a com.apptech.loop.NEXT >/dev/null; sleep 3
shot popup_1
adb shell input keyevent KEYCODE_BACK; sleep 1
adb shell am start -W -n $PKG/.EditActivity --es mission_id m00 >/dev/null; sleep 3
scrollshots edit_hourly 6
adb shell input keyevent KEYCODE_BACK; sleep 1
adb shell am start -W -n $PKG/.EditActivity --es mission_id m11 >/dev/null; sleep 3
scrollshots edit_urgent 5
for k in 1 2 3 4 5 6; do adb shell input swipe $CX $((H * 80 / 100)) $CX $((H * 20 / 100)) 150; done; sleep 1
taptext "더 보기 설정"; sleep 2
scrollshots edit_adv 7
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
adb shell am start -W -n $PKG/.MainActivity --ei tab 0 >/dev/null; sleep 3
for k in 1 2 3 4 5 6; do adb shell input swipe $CX $((H * 25 / 100)) $CX $((H * 85 / 100)) 150; done; sleep 1
shot dark_main_1
adb shell cmd uimode night no
# 체크 항목 일부만 한 미션: 카드 크게 → '✓ 한 것' 줄 눌러서 체크 풀기 창 → 하나 풀기
seedonly m16
adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 3
clearanr
shot partial_1
taptext "눌러서 체크 풀기"; sleep 2
shot partial_2
taptext "출석체크"; sleep 2
shot partial_3
taptext "행운상자"; sleep 1; taptext "출석체크"; sleep 1; taptext "룰렛"; sleep 2
shot partial_4
# 나중에: 다시 알림을 꺼 둔 미션도 30분 뒤 다시 울리게 예약되는지
seedonly m18
adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 3
clearanr
shot later_1
echo "now: $(adb shell date '+%H:%M:%S')"
taptext "나중에 ↓"; sleep 1
shot later_2
sleep 2
shot later_3
adb shell dumpsys alarm | grep -B1 -A4 "com.apptech.loop" | grep -E "origWhen|when=|RTC|ALARM" | head -10
# 미션 줄 길게 누르기 → 복제 → 이름을 고친 뒤 뒤로 가기 (저장할지 묻기) → 저장
adb shell am start -W -n $PKG/.MainActivity --ei tab 1 >/dev/null; sleep 3
clearanr
dumpui; XY=$(findxy "출석 (다시 알림 끔)")
echo "long-press at $XY"
[ -n "$XY" ] && adb shell input swipe $XY $XY 1200
sleep 2; shot rowmenu_1
taptext "복제해서"; sleep 3
shot copy_1
taptext "(복사)"; sleep 1
adb shell input keyevent KEYCODE_MOVE_END; adb shell input text "2"; sleep 1
adb shell input keyevent KEYCODE_BACK; sleep 1
dumpui; grep -q "고친 내용을 저장할까요" /tmp/ui.xml || { adb shell input keyevent KEYCODE_BACK; sleep 2; }
shot copy_2
taptext "저장" exact; sleep 3
shot copy_3
# 알림의 '나중에' 버튼: 앱을 열지 않고 바로 미루기
seedonly m18
adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 3
clearanr
adb shell input keyevent KEYCODE_HOME; sleep 1
adb shell cmd statusbar expand-notifications; sleep 2
shot noti_1
echo "now: $(adb shell date '+%H:%M:%S')"
taptext "나중에" exact; sleep 1
shot noti_2
sleep 2
shot noti_3
adb shell cmd statusbar collapse; sleep 1
adb shell dumpsys alarm | grep -B1 -A4 "com.apptech.loop" | grep -E "origWhen|when=|RTC|ALARM" | head -10
# 설정: 알림 시험 · 백업
adb shell am start -W -n $PKG/.MainActivity --ei tab 2 >/dev/null; sleep 3
clearanr
taptext "알림 시험" exact; sleep 1
adb shell cmd statusbar expand-notifications; sleep 2
shot testnoti_1
adb shell cmd statusbar collapse; sleep 1
for k in 1 2 3 4 5 6; do adb shell input swipe $CX $((H * 80 / 100)) $CX $((H * 20 / 100)) 150; done; sleep 1
taptext "미션 복사" exact; sleep 1
shot backup_1
taptext "붙여 넣어 되살리기" exact; sleep 2
shot backup_2
taptext "되살리기" exact; sleep 3
shot backup_3
# 할 일 순서: 정각마다 처음부터
adb shell am start -W -n $PKG/.MainActivity --ei tab 2 >/dev/null; sleep 3
for k in 1 2 3 4 5 6; do adb shell input swipe $CX $((H * 80 / 100)) $CX $((H * 20 / 100)) 150; done; sleep 1
taptext "정각마다 처음부터" exact; sleep 2
shot order_1
adb shell am start -W -n $PKG/.MainActivity --ei tab 1 >/dev/null; sleep 3
shot order_2
# 완료 기준 '열고 돌아오면 물어보기': 열기 → 알림 → 돌아오면 묻기 → 일부만 → 한 것 고르기
seedonly m20
adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 3
clearanr
shot ask_0
taptext "하나머니 열기"; sleep 4
adb shell cmd statusbar expand-notifications; sleep 2
shot ask_noti
adb shell cmd statusbar collapse; sleep 1
adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 3
shot ask_1
taptext "일부만 했어요" exact; sleep 2
shot ask_2
taptext "머니다트" exact; sleep 1
taptext "확인" exact; sleep 2
shot ask_3
# 완료 기준 '앱 열면 완료': 체크 항목 3개도 한꺼번에
seedonly m21
adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 3
clearanr
taptext "하나머니 열기"; sleep 4
adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 3
shot openall_1
adb shell am start -W -n $PKG/.EditActivity --es mission_id m21 >/dev/null; sleep 3
for k in 1 2 3 4; do adb shell input swipe $CX $((H * 80 / 100)) $CX $((H * 20 / 100)) 150; done; sleep 1
shot openall_edit
adb shell input keyevent KEYCODE_BACK; sleep 1
# 마감 임박 알림: 맨 위 + 제목
seedonly m19,m00,m18
adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 3
clearanr
shot imminent_1
adb shell input keyevent KEYCODE_HOME; sleep 1
adb shell cmd statusbar expand-notifications; sleep 2
shot imminent_noti
adb shell cmd statusbar collapse; sleep 1
# 조용한 시간 (지금 포함): 할 일 탭 상태 줄 · 다음 알림 · 설정 · 알림 제목
QUIET=1 EXTRA=1 MIX=1 python3 .github/uicheck/seed.py /tmp/apptech-q.xml
adb push /tmp/apptech-q.xml /data/local/tmp/apptech.xml >/dev/null
adb shell chmod 644 /data/local/tmp/apptech.xml
adb shell am force-stop $PKG
adb shell "run-as $PKG sh -c 'cp /data/local/tmp/apptech.xml shared_prefs/apptech.xml'"
adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 3
clearanr
scrollshots quiet_main 4
adb shell am start -W -n $PKG/.MainActivity --ei tab 2 >/dev/null; sleep 3
for k in 1 2; do adb shell input swipe $CX $((H * 70 / 100)) $CX $((H * 40 / 100)) 300; done; sleep 1
shot quiet_settings
taptext "시작 " ; sleep 2
shot quiet_picker
adb shell input keyevent KEYCODE_BACK; sleep 1
adb shell input keyevent KEYCODE_HOME; sleep 1
adb shell cmd statusbar expand-notifications; sleep 2
shot quiet_noti
adb shell cmd statusbar collapse; sleep 1
# 조용히 미션 편집 화면
adb shell am start -W -n $PKG/.EditActivity --es mission_id m07 >/dev/null; sleep 3
scrollshots edit_quiet 4
adb shell input keyevent KEYCODE_BACK; sleep 1
adb logcat -d | grep -A30 "FATAL EXCEPTION" || echo "FATAL 없음"
emit
exit 0
