# 에뮬레이터 테스트용: 미션 4개를 넣은 설정 파일을 만든다
import json, time, sys
from xml.sax.saxutils import escape
now = int(time.time() * 1000)
apps = [("com.android.settings", "설정"), ("com.android.contacts", "연락처"),
        ("com.android.dialer", "전화"), ("com.android.camera2", "카메라")]
ms = []
for i, (pkg, label) in enumerate(apps):
    ms.append(dict(id="m%d" % i, pkg=pkg, appLabel=label, title="미션 %d" % (i + 1),
                   type=[0, 1, 3, 2][i], every=60, offset=0, times="08:00, 13:00" if i == 1 else "09:00",
                   after=60, start=0, end=23 * 60 + 59, enabled=True, main=(i == 0), lastDone=now,
                   steps="출석체크\n래플 응모" if i == 2 else "", nag=30 if i == 1 else 0, doneMode=-1))
xml = ("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n"
       '    <string name="missions">%s</string>\n'
       '    <int name="tplVersion" value="5" />\n'
       '    <boolean name="init" value="true" />\n</map>\n') % escape(json.dumps(ms, ensure_ascii=False), {'"': "&quot;"})
open(sys.argv[1], "w", encoding="utf-8").write(xml)
