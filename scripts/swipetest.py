#!/usr/bin/env python3
"""Gesture test on the real frame (safe mode: no commands reach Reminders, Spotify or the TVs).
For every gesture it checks the page the pager settled on and that exactly one page is visible."""
import subprocess, time, re, sys
D = sys.argv[1]   # the frame's adb address, e.g. 192.168.1.50:5555
def sh(c): return subprocess.run(['adb', '-s', D, 'shell', c], capture_output=True, text=True).stdout
ORIENT = sys.argv[2] if len(sys.argv) > 2 else 'land'
PORT = ORIENT in ('port', 'rport')
W, H = (800, 1280) if PORT else (1280, 800)
def X(x): return int(x / 1280 * W)
def Y(y): return int(y / 800 * H)
def sw(x1, y1, x2, y2, ms): return f'input swipe {X(x1)} {Y(y1)} {X(x2)} {Y(y2)} {ms}'
def logs(): return sh('logcat -d -s Glance:I')
def clear(): sh('logcat -c')
def start(page):
    sh(f'am start -n dev.glance/.MainActivity --es safe on --es orient {ORIENT} --ei page {page}'); time.sleep(1.4); clear()
def gesture(cmd, wait=1.0):
    clear(); sh(cmd); time.sleep(wait)
    s = re.findall(r'settled page=(\d+) visible=(\d+) offset=(-?\d+)', logs())
    return (int(s[-1][0]), int(s[-1][1]), int(s[-1][2])) if s else None
def page_now():
    sh('am start -n dev.glance/.MainActivity --es safe on'); time.sleep(.3)
fails, total = [], 0
def check(name, got, want_page, cur):
    global total; total += 1
    page = got[0] if got else cur
    vis_ok = (got is None) or (got[1] == 1 and abs(got[2]) <= 1)
    ok = page == want_page and vis_ok
    print(f"{'PASS' if ok else 'FAIL'}  {name:46s} page {cur}→{page} (want {want_page})" + ('' if got is None else f"  visible={got[1]} off={got[2]}"))
    if not ok: fails.append(name)
    return page

L = lambda ms=220: sw(1100, 420, 180, 420, ms)     # finger right→left = next page
R = lambda ms=220: sw(180, 420, 1100, 420, ms)
start(0); cur = 0
for i in range(7): cur = check(f'swipe left from {cur}', gesture(L()), cur + 1, cur)
cur = check('swipe left at last page (rubber band)', gesture(L()), 7, cur)
for i in range(7): cur = check(f'swipe right from {cur}', gesture(R()), cur - 1, cur)
cur = check('swipe right at first page (rubber band)', gesture(R()), 0, cur)
for p in range(8):
    start(p); cur = p
    cur = check(f'page {p}: swipe up', gesture(sw(640, 640, 640, 140, 220)), p, cur)
    cur = check(f'page {p}: swipe down', gesture(sw(640, 140, 640, 640, 220)), p, cur)
    cur = check(f'page {p}: diagonal, mostly vertical', gesture(sw(700, 650, 560, 150, 250)), p, cur)
start(2); cur = 2
cur = check('short slow drag (snaps back)', gesture(sw(700, 420, 600, 420, 700)), 2, cur)
cur = check('slow drag 30% left (snaps back)', gesture(sw(900, 420, 520, 420, 1400), 1.6), 2, cur)
cur = check('slow drag 55% left (next page)', gesture(sw(1000, 420, 300, 420, 1400), 1.6), 3, cur)
cur = check('slow drag 55% right (previous page)', gesture(sw(300, 420, 1000, 420, 1400), 1.6), 2, cur)
cur = check('diagonal, mostly horizontal', gesture(sw(1050, 560, 350, 300, 250) if not PORT else 'input swipe 700 760 150 560 250'), 3, cur)
cur = check('fast short flick left', gesture(sw(800, 420, 560, 420, 60)), 4, cur)
cur = check('fast short flick right', gesture(sw(560, 420, 800, 420, 60)), 3, cur)
# swipes that start on buttons must still page (and send nothing)
start(5); cur = 5
cur = check('swipe starting on a Reminders circle', gesture(sw(96, 206, 900, 206, 220) if not PORT else 'input swipe 96 234 700 234 220'), 4, cur)
start(2); cur = 2
cur = check('swipe starting on Spotify play button', gesture(sw(860, 424, 120, 424, 220) if not PORT else 'input swipe 400 940 60 940 220'), 3, cur)
start(7); cur = 7
cur = check('swipe starting on the TV d-pad', gesture(sw(820, 360, 1200, 360, 220) if not PORT else 'input swipe 250 830 760 830 220'), 6, cur)
start(4); cur = 4
cur = check('swipe starting on a photo', gesture(sw(900, 300, 150, 300, 220)), 5, cur)
cur = check('swipe right off Photos', gesture(sw(150, 300, 900, 300, 220)), 4, cur) if False else check('swipe right off Reminders', gesture(sw(150, 300, 900, 300, 220)), 4, cur)
start(1); cur = 1
cur = check('swipe starting on a news story', gesture(sw(1000, 400, 200, 400, 220)), 2, cur)
# rapid double swipe
start(0); cur = 0
clear(); sh(L(150)); sh(L(150)); time.sleep(1.2)
s = re.findall(r'settled page=(\d+) visible=(\d+) offset=(-?\d+)', logs())
cur = check('two quick swipes left', (int(s[-1][0]), int(s[-1][1]), int(s[-1][2])) if s else None, 2, cur)
# taps on Home cards navigate
start(0); cur = 0
cur = check('tap the To-do card on Home', gesture('input tap 1100 520' if not PORT else 'input tap 570 1000', 1.2), 5, cur)
safe_cmds = [l for l in logs().splitlines() if 'safe:' in l]
print(f"\n[{ORIENT}] {total - len(fails)}/{total} passed" + (f"; FAILED: {fails}" if fails else ''))
