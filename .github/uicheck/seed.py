# 에뮬레이터 테스트용: 실제 쓰는 구성과 비슷한 미션 11개 (할 일 카드가 여러 개 뜨도록 lastDone=0)
import json, time, sys
from xml.sax.saxutils import escape
apps = ["com.android.settings", "com.android.chrome", "com.android.contacts", "com.android.dialer",
        "com.google.android.apps.maps", "com.android.camera2"]
HOURLY = "머니사다리\n머니다트\n황금머니알\n긁고머니쌓기 · 래플\n이겨라머니\n머니운세\n머니타로"
rows = [
    (0, "하나머니", "정각 미션", 0, "", HOURLY, 20, True, 0, 0),
    (0, "하나머니", "1시간마다", 2, "", "보석모으기\n머니다트", 0, False, 0, 0),
    (0, "하나머니", "오늘 할 일", 3, "07:00", "출석체크\n행운상자", 60, False, 0, 0),
    (1, "카카오페이", "습관 기록", 1, "08:00, 12:00, 18:00", "", 30, False, 0, 0),
    (1, "카카오페이", "출석체크 · 쿠팡 (오전/오후)", 1, "08:00, 13:00", "출석체크\n쿠팡 보는 버튼 누르기", 30, False, 0, 0),
    (1, "카카오페이", "하루 한 번", 3, "12:00", "쬬르디뽑기", 60, False, 0, 0),
    (2, "네이버페이", "오늘 할 일", 3, "09:00", "출석체크 [하루1번]\n오늘운세\n성장미션", 60, False, 0, 0),
    (3, "영끌", "출석·냉장고 (오전/오후)", 1, "08:00, 13:00", "출석체크\n냉장고 열기", 30, False, 0, 0),
    (3, "영끌", "냉장고 선물", 2, "", "", 0, False, 0, 0),
    (3, "영끌", "오늘 안에", 3, "09:00", "영끌복권 ×3\n광고보고 포인트받기 ×7", 180, False, 0, 0),
    (4, "돈이돼지", "기간 래플 응모", 3, "09:00", "출석체크\n래플 응모", 120, False, 20261201, 20261218),
]
import os
MIX = os.environ.get("MIX") == "1"
lt = time.localtime()
def hm(dmin):
    t = (lt.tm_hour * 60 + lt.tm_min + dmin) % 1440
    return "%02d:%02d" % (t // 60, t % 60)
day0 = int(time.mktime((lt.tm_year, lt.tm_mon, lt.tm_mday, 0, 0, 0, 0, 0, -1)) * 1000)
now = int(time.time() * 1000)
if MIX:  # 일부는 아직 시간이 안 된 미션으로 (다음 알림·미리 완료 보이게)
    r = list(rows)
    r[3] = (1, "카카오페이", "습관 기록", 1, hm(50) + ", " + hm(240), "", 30, False, 0, 0)
    r[5] = (1, "카카오페이", "하루 한 번", 3, hm(90), "쬬르디뽑기", 60, False, 0, 0)
    r[6] = (2, "네이버페이", "오늘 할 일", 3, hm(120), "출석체크 [하루1번]\n오늘운세\n성장미션", 60, False, 0, 0)
    r[7] = (3, "영끌", "출석체크", 1, hm(30) + ", " + hm(300), "", 30, False, 0, 0)
    rows = r
ms = []
for i, (a, label, title, typ, times, steps, nag, main, fd, td) in enumerate(rows):
    ms.append(dict(id="m%02d" % i, pkg=apps[a], appLabel=label, title=title, type=typ, every=60, offset=0,
                   times=times, after=60, start=0, end=23 * 60 + 59, enabled=True, main=main,
                   lastDone=(now if (MIX and i in (3, 7)) else day0 if (MIX and i in (5, 6)) else 0),
                   steps=steps, nag=nag, doneMode=-1, fromDay=fd, toDay=td, tpl=True))
xml = ("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n"
       '    <string name="missions">%s</string>\n'
       '    <int name="tplVersion" value="5" />\n'
       '    <boolean name="init" value="true" />\n</map>\n') % escape(json.dumps(ms, ensure_ascii=False), {'"': "&quot;"})
open(sys.argv[1], "w", encoding="utf-8").write(xml)
