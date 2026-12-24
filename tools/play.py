"""Plays the game by touch on a 1080x2400 phone emulator and keeps screenshots.

python tools/play.py <debug apk> <re-signed release apk> <output folder>
What a touch did is read back from the app's own save, so a touch that only looks right does not pass.
The bees work by the clock: what they should have brought in between two saves is reckoned here from the hive as it was written down, and compared.
"""
import re, subprocess, sys, time
from pathlib import Path

DEBUG, RELEASE, OUT = sys.argv[1], sys.argv[2], Path(sys.argv[3])
PKG = "com.jeiel85.kkuldanji.debug"; D = 2.625
OUT.mkdir(parents=True, exist_ok=True)

def adb(*a, raw=False, wait=240):
    # A command the emulator never answers is named at once, instead of holding the whole run until its time is up.
    try: r = subprocess.run(["adb", *a], capture_output=True, check=True, timeout=wait).stdout
    except subprocess.TimeoutExpired: print(f"FAILED adb {' '.join(a)[:90]} gave no answer in {wait} s", flush=True); raise
    return r if raw else r.decode("utf-8", "replace")
def sh(c): return adb("shell", c)
def shot(name): (OUT / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p", raw=True)); print("shot", name, flush=True)
def save(): return sh(f"run-as {PKG} cat shared_prefs/play.xml 2>/dev/null || true")
def screen(tries=3):
    xml = sh("uiautomator dump /data/local/tmp/u.xml >/dev/null 2>&1; cat /data/local/tmp/u.xml 2>/dev/null; rm -f /data/local/tmp/u.xml")
    # Another app of the emulator that hangs puts its dialog over the game: it is told to wait, and the screen is read again.
    m = re.search(r'text="Wait"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
    if not m or not tries: return xml
    x0, y0, x1, y1 = map(int, m.groups()); sh(f"input tap {(x0 + x1) // 2} {(y0 + y1) // 2}"); time.sleep(1)
    return screen(tries - 1)
def drag(a, b, ms=260): sh(f"input swipe {int(a[0])} {int(a[1])} {int(b[0])} {int(b[1])} {ms}"); time.sleep(.5)
def tap(p): sh(f"input tap {int(p[0])} {int(p[1])}"); time.sleep(.7)
def check(ok, what, seconds=6):
    """ok may be a function: it is then asked again for a few seconds. The game writes its save a moment after the screen shows the change,
    and on a slow emulator that moment can outlast the pause after a tap."""
    if callable(ok):
        end = time.time() + seconds; good = ok()
        while not good and time.time() < end: time.sleep(.5); good = ok()
        ok = good
    print("ok" if ok else "FAILED", what, flush=True)
    if not ok:
        # What the screen reader's tree held at that moment, for whoever reads the log: every described thing, and whether it can be pressed.
        shot("failed"); xml = screen(); (OUT / "failed.xml").write_text(xml, "utf-8")
        print("on the screen:", [f"{d} ({'on' if e == 'true' else 'off'})" for d, e in re.findall(r'content-desc="([^"]+)"[^>]*?enabled="(true|false)"', xml)][:40], flush=True)
        raise SystemExit(what)
def wait(f, seconds=4):
    """What f gives, asked again for a few seconds while it gives nothing: the save and the screen reader's tree both lag a little behind a touch."""
    end = time.time() + seconds; v = f()
    while not v and time.time() < end: time.sleep(.5); v = f()
    return v
def press(p, done, what, seconds=8):
    """Taps p and waits for done. The emulator now and then loses a tap while the game is still warming up: it is then tapped once more, and that is said."""
    tap(p)
    if not wait(done, seconds): print("a second tap for:", what, flush=True); tap(p)
    check(done, what, seconds)
adb("install", "-r", DEBUG)
sh("settings put global hide_error_dialogs 1")  # dialogs about other apps of the emulator would cover the game
sh("cmd overlay enable com.android.internal.systemui.navbar.gestural || true"); time.sleep(3)
def settle(limit=90):
    """For a minute or so after the emulator says it is up it is still busy starting its own apps, and a touch or a save can then come seconds late.
    The game is started once the processors are mostly idle; after `limit` seconds it is started anyway. How idle they were is said either way."""
    def idle():
        try: a = [int(v) for v in sh("head -1 /proc/stat").split()[1:9]]; time.sleep(2); b = [int(v) for v in sh("head -1 /proc/stat").split()[1:9]]
        except (ValueError, subprocess.CalledProcessError): return None
        d = [y - x for x, y in zip(a, b)]; return d[3] / max(1, sum(d))
    began = time.time(); share = idle()
    while share is not None and share < .6 and time.time() - began < limit: time.sleep(3); share = idle()
    print("how busy the emulator is could not be read" if share is None else f"the emulator was {share:.0%} idle after {time.time() - began:.0f} s", flush=True)
def find(words, xml=None):
    """The middle of the thing on the screen that says exactly these words, or None."""
    m = re.search(rf'(?:text|content-desc)="{re.escape(words)}"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml or screen())
    return ((int(m[1]) + int(m[3])) / 2, (int(m[2]) + int(m[4])) / 2) if m else None
def state():
    """The hive as the game last wrote it down: honey in hand, bees, what was bought, the jar and what is in it, and the moment up to which the bees' work is counted."""
    m = re.search(r'name="log">([^<]*)<', save())
    if not m or m[1].count(";") != 5: return None
    _, h, l, j, p, c = m[1].split(";"); l = [int(x) for x in l.split(".")]
    return {"honey": float(h), "bees": 1 + l[0], "blooms": l[1], "wings": l[2], "combs": l[3], "jar": int(j), "poured": float(p), "clock": int(c)}
def rate(s): return s["bees"] * 1.6 ** s["blooms"] / max(2.0, 6 * .93 ** s["wings"]) * (1 + .15 * (s["jar"] - 1))
def clock(): return int(sh("date +%s").strip()) * 1000
def written(honey=0, levels=(0, 0, 0, 0), jar=1, poured=0, ago=0):
    """A hive as the game would have written it down `ago` seconds before now."""
    return f"1;{float(honey)};{'.'.join(map(str, levels))};{jar};{float(poured)};{clock() - ago * 1000}"
def start(log=None, fresh=False):
    """Starts the game: as it was left, with the hive written in `log`, or `fresh` with nothing written down at all. Gives the screen as it came up."""
    sh(f"am force-stop {PKG}")
    if log is not None or fresh:
        xml = f'<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map>{f"""<string name="log">{log}</string>""" if log else ""}</map>'
        subprocess.run(["adb", "shell", f"run-as {PKG} sh -c 'mkdir -p shared_prefs; cat > shared_prefs/play.xml'"], input=xml.encode(), check=True)
    sh(f"am start -W -n {PKG}/com.jeiel85.kkuldanji.ui.MainActivity"); began = time.time(); xml = screen()
    while "번째 단지" not in xml:
        if time.time() - began > 40: check(False, "the game came up")
        xml = screen()
    return xml
def node(words, xml=None):
    """The thing on the screen whose words for a screen reader begin with these: all of its words, its middle, and whether it can be pressed."""
    m = re.search(rf'content-desc="({re.escape(words)}[^"]*)"[^>]*?enabled="(true|false)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml or screen())
    return {"says": m[1], "on": m[2] == "true", "at": ((int(m[3]) + int(m[5])) / 2, (int(m[4]) + int(m[6])) / 2)} if m else None
def ready(words): return wait(lambda: (lambda n: n if n and n["on"] else None)(node(words)), 12)
def away(xml):
    """What the game says the bees brought in while it was closed, if it says so."""
    m = re.search(r'자리를 비운 동안(?:&#10;|\s)*꿀 ([\d,]+)방울이 모였어요', xml); return (int(m[1].replace(",", "")), "시간 치만" in xml) if m else None

settle(); start(fresh=True)
shot("1-start")
s = wait(state, 10); check(s and s["jar"] == 1 and s["bees"] == 1 and s["poured"] == 0 and s["honey"] < 6, "a new hive: one bee, an empty jar, hardly a drop of honey")
meadow = wait(lambda: node("1번째 단지 "), 8); check(meadow and "아카시아꿀" in meadow["says"] and "200방울이면 가득" in meadow["says"], f"the meadow tells a screen reader of the jar and the honey: {meadow and meadow['says']}")
# Ten taps on the meadow: a drop from each flower shaken, on top of what the bee brings in by the clock.
a = state()
for _ in range(10): tap(meadow["at"])
check(lambda: state()["honey"] - a["honey"] >= 8, "taps on the meadow shook honey from the flowers", 8); time.sleep(1); b = state()
shaken = b["honey"] - a["honey"] - rate(a) * (b["clock"] - a["clock"]) / 1000
check(abs(shaken - round(shaken)) < .05 and 8 <= round(shaken) <= 10, f"ten taps gave {round(shaken)} drops, one a flower, beside what one bee brought in {(b['clock'] - a['clock']) / 1000:.0f} s"); shot("2-shaken")
while not (node("벌 늘리기") or {"on": False})["on"] and state()["honey"] < 14: tap(meadow["at"])
bee = ready("벌 늘리기"); check(bee and "지금 1마리, 값 꿀 10방울" in bee["says"], f"a second bee can be paid for: {bee and bee['says']}")
bloom = wait(lambda: node("꽃 가꾸기"), 8); check(bloom and not bloom["on"] and "값 꿀 60방울" in bloom["says"], "richer flowers cost 60 drops and cannot be paid for yet")
tap(bloom["at"]); time.sleep(1); check(state()["blooms"] == 0, "a press on what cannot be paid for buys nothing")
c = state(); tap(bee["at"]); check(lambda: state()["bees"] == 2, "a press bought a second bee", 8); d = state(); dt = (d["clock"] - c["clock"]) / 1000
check(c["honey"] - 10 + rate(c) * dt - .5 <= d["honey"] <= c["honey"] - 10 + rate(d) * dt + .5, f"ten drops were paid for it: {c['honey']:.1f} in hand before, {d['honey']:.1f} after {dt:.0f} s")
bee = wait(lambda: node("벌 늘리기, 지금 2마리"), 8); check(bee and "값 꿀 13방울" in bee["says"], "the next bee costs 13")
kept = state(); start(); check(lambda: (lambda s: s and s["bees"] == 2 and s["honey"] >= kept["honey"] - .01)(state()), "after a restart the hive is as it was left", 10)
check(lambda: state()["clock"] > kept["clock"], "and the bees have gone on working", 12); e = state()
check(abs(e["honey"] - kept["honey"] - rate(kept) * (e["clock"] - kept["clock"]) / 1000) < .5, "by the clock: two bees, a drop each every six seconds")

# An hour away with five bees on richer flowers, and ten hours away with a comb that holds two.
got = away(start(written(honey=100, levels=(4, 1, 0, 0), ago=3600))) or wait(lambda: away(screen()), 8); per = 5 * 1.6 / 6
check(got and 3600 * per - 1 <= got[0] <= 3720 * per and not got[1], f"back after an hour, the game says the bees brought in {got and got[0]} drops: an hour's work of five bees ({3600 * per:.0f})"); shot("3-back")
check(lambda: 100 + got[0] - 1 <= state()["honey"] <= 100 + got[0] + 60 * per, "and they are in hand", 10)
got = away(start(written(levels=(4, 1, 0, 0), ago=36000))) or wait(lambda: away(screen()), 8)
check(got and 7200 * per - 1 <= got[0] <= 7200 * per + 1 and got[1], f"back after ten hours it is {got and got[0]} drops: two hours' work ({7200 * per:.0f}), all the comb holds, and the game says so")

# Honey goes into the jar; a full jar goes on the shelf.
start(written(honey=150)); pour = ready("단지에 담기"); check(pour and "단지에 0방울, 200방울이면 가득" in pour["says"], f"the jar can be poured into: {pour and pour['says']}")
tap(pour["at"]); check(lambda: 150 <= state()["poured"] <= 154 and state()["honey"] < 4, "all the honey in hand went into the jar", 8)
start(written(honey=500, poured=150)); tap(ready("단지에 담기")["at"])
check(lambda: state()["poured"] == 200 and 449 <= state()["honey"] <= 462, "the jar took the fifty drops it still held, and the rest stayed in hand", 8)
check(lambda: "가득 채웠어요" in screen(), "the jar is told to be full", 12); time.sleep(2.5); shot("4-full")
kept = state(); tap(find("다음 단지로")); check(lambda: state()["jar"] == 2 and state()["poured"] == 0 and state()["honey"] >= kept["honey"] - .01, "the next jar came, and the honey in hand stayed", 8)
second = wait(lambda: node("2번째 단지 "), 8); check(second and "유채꿀" in second["says"] and "440방울이면 가득" in second["says"], f"it is a larger jar for another honey: {second and second['says']}")

# A hive well on its way: the numbers told, and everything for sale within reach.
rich = lambda: written(honey=123456, levels=(11, 4, 5, 2), jar=5, poured=3000)
start(rich()); m = wait(lambda: node("5번째 단지 "), 8)
check(m and "꿀 12.3만방울" in m["says"] and "1초에 30.1방울" in m["says"] and "단지에 3,000방울, 4,685방울이면 가득" in m["says"], f"a rich hive is told in short numbers: {m and m['says']}")
for words, key, was in (("꽃 가꾸기", "blooms", 4), ("날갯짓", "wings", 5), ("벌집 넓히기", "combs", 2), ("벌 늘리기", "bees", 12)):
    n = ready(words); check(n is not None, f"{words} can be paid for"); tap(n["at"]); check(lambda: state()[key] == was + 1, f"a press on {words} bought one more", 8)
comb = wait(lambda: node("벌집 넓히기, 지금 5시간"), 8); check(comb is not None, "the comb now holds five hours of work"); shot("5-rich")
tap(find("채운 단지 보기")); time.sleep(6); shot("6-shelf")
for size in ("2400x1080", "1080x420", "420x1080"):  # a phone on its side, and a sliver of a split screen both ways
    sh(f"wm size {size}"); time.sleep(3); start(rich()); shot(f"size-{size}")
    if size == "2400x1080":
        # On its side the buttons stand beside the meadow: they still buy, and the meadow still gives.
        n = ready("벌 늘리기"); check(n is not None, "on its side a bee can still be paid for"); tap(n["at"]); check(lambda: state()["bees"] == 13, "and a press bought it", 8)
        m = wait(lambda: node("5번째 단지 "), 8); f = state(); tap(m["at"]); check(lambda: state()["honey"] - f["honey"] >= 40, "a tap on the meadow shook a flower", 8); shot("size-2400x1080-bought")
    sw, shh = map(int, size.split("x"))
    for x, y in ((.3, .6), (.7, .8), (.5, .5), (.2, .5)): tap((x * sw, y * shh))
sh("wm size reset"); time.sleep(3); start(rich())
print(sh(f"monkey -p {PKG} -s 7 --throttle 15 --pct-touch 60 --pct-motion 30 --pct-rotation 5 --pct-syskeys 0 --pct-appswitch 5 --ignore-security-exceptions 3000 2>&1 | tail -3"))
sh("cmd statusbar collapse"); sh("input keyevent 4")  # the monkey sometimes leaves the shade of the system, or a dialog opened from it, over the game
# Other apps on the emulator crash too, so keep every trace but judge only by this game's.
crashes = adb("logcat", "-b", "crash", "-d"); (OUT / "crashes.txt").write_text(crashes, "utf-8")
check(f"Process: {PKG}" not in crashes and f">>> {PKG} <<<" not in crashes, "the game never crashed"); print(adb("logcat", "-d", "-s", "Kkuldanji:W")[-300:])
s = state(); check(s and s["honey"] >= 0 and s["poured"] >= 0 and 1 <= s["jar"] <= 400, "and the hive it wrote down is still a hive")
sh("input keyevent 3"); time.sleep(1)  # home first: what the monkey left open is not in the way of the next start
adb("install", "-r", RELEASE); sh("am start -n com.jeiel85.kkuldanji/.ui.MainActivity")
check(lambda: "com.jeiel85.kkuldanji/" in sh("dumpsys activity activities | grep topResumed || true"), "the shrunk release build runs", 30); time.sleep(6); shot("7-release")
