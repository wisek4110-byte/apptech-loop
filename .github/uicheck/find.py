# uiautomator 덤프에서 글자가 prefix로 시작하는 첫 요소의 가운데 좌표
import re, sys
s = open(sys.argv[1], encoding="utf-8").read()
pre = sys.argv[2]
for m in re.finditer(r'<node [^>]*text="([^"]*)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', s):
    if m.group(1).startswith(pre):
        x1, y1, x2, y2 = map(int, m.groups()[1:])
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
