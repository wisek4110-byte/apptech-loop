# uiautomator 덤프에서 순서 바꾸기 손잡이(≡) 위치를 찾는다
import re, sys
s = open(sys.argv[1], encoding="utf-8").read()
for m in re.finditer(r'<node [^>]*content-desc="끌어서 순서 바꾸기"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', s):
    x1, y1, x2, y2 = map(int, m.groups())
    print((x1 + x2) // 2, (y1 + y2) // 2)
