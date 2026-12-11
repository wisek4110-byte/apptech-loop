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
# EXTRA=1 (화면 촬영용): 긴급 · 하루 최대 횟수 · 날짜+시각 기간 래플 미션을 더한다. 점검(run.sh)의 11개 구성은 그대로 둔다.
if os.environ.get("EXTRA") == "1":
    today = lt.tm_year * 10000 + lt.tm_mon * 100 + lt.tm_mday
    nowmin = lt.tm_hour * 60 + lt.tm_min
    base = dict(pkg=apps[0], every=60, offset=0, after=60, start=0, end=23 * 60 + 59, enabled=True, main=False,
                lastDone=0, steps="", nag=0, doneMode=-1, fromDay=0, toDay=0, tpl=False)
    def add(i, **kw):
        d = dict(base); d.update(kw); d["id"] = "m%02d" % i; ms.append(d)
    # 긴급: 하루 한 번 00:01부터 → 거의 하루 종일 떠 있고 자정이 마감
    add(11, pkg=apps[1], appLabel="카카오페이", title="습관 기록 (긴급)", type=3, times="00:01",
        urgent=True, windowMin=0, warnMin=30, nag=15, steps="습관 기록 남기기")
    # 하루 최대 5번을 이미 채운 정각 미션 → 더 안 울리고 내일부터
    add(12, pkg=apps[0], appLabel="하나머니", title="머니다트 (하루 5번)", type=0, maxPerDay=5, doneCount=5, doneDay=today)
    # 하루 최대 3번 중 1번 한 정각 미션 → 카드에 '오늘 1/3회'
    add(13, pkg=apps[0], appLabel="하나머니", title="황금알 (하루 3번)", type=0, maxPerDay=3, doneCount=1, doneDay=today, steps="알 깨기")
    # 래플: 오늘 마감 시각(지금부터 3시간 뒤, 밤이면 23:59) 전까지
    add(14, pkg=apps[4], appLabel="돈이돼지", title="래플 응모 (마감 시각)", type=3, times="00:01", urgent=True, warnMin=60, nag=120,
        steps="래플 응모", fromDay=today, fromMin=0, toDay=today, toMin=min(1439, nowmin + 180))
    # 단발 래플: 마감(3일 뒤 18:00) 전까지 한 번만 응모하면 끝
    add(15, pkg=apps[4], appLabel="돈이돼지", title="래플 응모 (한 번)", type=3, times="00:01", urgent=True, warnMin=60, nag=120,
        once=True, doneMode=2, fromDay=today, fromMin=0,
        toDay=int(time.strftime("%Y%m%d", time.localtime(time.time() + 3 * 86400))), toMin=18 * 60)
    # 체크 항목 3개 중 1개만 한 미션 ('앱 열면 완료'로 골랐어도 한 것만 체크) → 카드에 '✓ 한 것: 출석체크 · 눌러서 체크 풀기'
    cyc = int(time.mktime(time.strptime("%d 0001" % today, "%Y%m%d %H%M"))) * 1000
    add(16, pkg=apps[1], appLabel="카카오페이", title="오늘 할 일 (일부만)", type=3, times="00:01", doneMode=1,
        steps="출석체크\n행운상자\n룰렛", stepsDone="0:1", stepsKey=cyc)
    # 나중에로 미룬 미션 (다시 알림 꺼 둠, 5분 전에 미룸 → 25분 뒤 다시 알림) / 아직 안 미룬 같은 미션
    # (이름에 '출석'이 있어도 조용히는 끔: 다시 울리는지 보려고)
    add(17, pkg=apps[1], appLabel="카카오페이", title="출석 (나중에 미룸)", type=3, times="00:01", nag=0, laterAt=now - 5 * 60_000, quiet=False)
    add(18, pkg=apps[1], appLabel="카카오페이", title="출석 (다시 알림 끔)", type=3, times="00:01", nag=0, quiet=False)
    # 마감 임박: 40분 뒤 마감, 60분 전부터 임박 → 지금 맨 위
    add(19, pkg=apps[4], appLabel="돈이돼지", title="래플 (마감 임박)", type=3, times="00:01", urgent=True, warnMin=60, nag=120,
        steps="래플 응모", fromDay=today, fromMin=0, toDay=today, toMin=min(1439, nowmin + 40))
    # 완료 기준: 열고 돌아오면 물어보기 / 앱 열면 한꺼번에 완료 (체크 항목 3개)
    add(20, pkg=apps[0], appLabel="하나머니", title="정각 (물어보기)", type=0, doneMode=3,
        steps="머니사다리\n머니다트\n황금머니알")
    add(21, pkg=apps[0], appLabel="하나머니", title="정각 (열면 완료)", type=0, doneMode=1,
        steps="머니사다리\n머니다트\n황금머니알")
# ONLY=m16,... 이면 그 미션만 남긴다 (카드 한 장을 크게 찍을 때)
if os.environ.get("ONLY"):
    keep = os.environ["ONLY"].split(",")
    ms = [m for m in ms if m["id"] in keep]
# QUIET=1: 지금이 조용한 시간 (1시간 전 ~ 2시간 뒤, 매일)
extra = ""
if os.environ.get("QUIET") == "1":
    nm = lt.tm_hour * 60 + lt.tm_min
    extra = ('    <boolean name="quietOn" value="true" />\n    <int name="quietStart" value="%d" />\n'
             '    <int name="quietEnd" value="%d" />\n    <int name="quietDays" value="0" />\n') % ((nm - 60) % 1440, (nm + 120) % 1440)
xml = ("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n"
       '    <string name="missions">%s</string>\n'
       '    <int name="tplVersion" value="5" />\n'
       '    <boolean name="init" value="true" />\n%s</map>\n') % (escape(json.dumps(ms, ensure_ascii=False), {'"': "&quot;"}), extra)
open(sys.argv[1], "w", encoding="utf-8").write(xml)
