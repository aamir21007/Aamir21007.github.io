#!/usr/bin/env python3
"""Uses the app on an emulator the way a person would, and prints small pictures of every step into the log.

    phonetest.py <signed.apk> [brief]

Pictures come out as blocks between "===SHOT <name>" and "===END"; tools/shots.py turns a log back into files.
Exits with an error if the app crashed or a step that must work did not.
"""
import base64, io, os, re, subprocess, sys, time, shlex
import xml.etree.ElementTree as ET
from PIL import Image

PKG = "io.github.aamir21007.dolls"
APK = sys.argv[1]
BRIEF = "brief" in sys.argv[2:]
bad = []

def adb(*a, t=60, raw=False):
    try: r = subprocess.run(["adb", *a], capture_output=True, timeout=t)
    except subprocess.TimeoutExpired: print("TIMEOUT", a[:4]); return b"" if raw else ""
    return r.stdout if raw else (r.stdout + r.stderr).decode(errors="replace")
def sh(*a, t=60): return adb("shell", *a, t=t)
def say(*a, sep=" "): print(">>", *a, sep=sep, flush=True)
def check(ok, what):
    say(("ok   " if ok else "FAIL ") + what)
    if not ok: bad.append(what)
    return ok

SDK = int(sh("getprop", "ro.build.version.sdk").strip() or 0)
W, H = map(int, re.search(r"(\d+)x(\d+)", sh("wm", "size")).groups())

def cap():
    b = adb("exec-out", "screencap", "-p", t=30, raw=True)
    try: return Image.open(io.BytesIO(b)).convert("RGB")
    except Exception as e: say("no picture:", e); return Image.new("RGB", (W, H))
def emit(name, im, width=400, q=80):
    if im.width > width: im = im.resize((width, round(im.height * width / im.width)), Image.LANCZOS)
    b = io.BytesIO(); im.save(b, "JPEG", quality=q); s = base64.b64encode(b.getvalue()).decode()
    print("===SHOT", name); [print(s[i:i + 6000]) for i in range(0, len(s), 6000)]; print("===END", flush=True)
def shot(name, wait=0.0): time.sleep(wait); emit(name, cap())

def nodes():
    for _ in range(5):
        # Without the old one gone first, a screen that never comes to rest would be answered with yesterday's news.
        sh("rm", "-f", "/sdcard/u.xml"); sh("uiautomator", "dump", "/sdcard/u.xml", t=40); x = sh("cat", "/sdcard/u.xml")
        try: out = [n.attrib for n in ET.fromstring(x[x.index("<?xml"):]).iter("node")]
        except Exception: time.sleep(0.7); continue
        stuck = next((n["text"] for n in out if re.search(r"(isn.t responding|keeps stopping|has stopped)", n.get("text", ""))), None)
        if not stuck: return out
        # Emulators freeze their own launcher now and then. That is not our business, unless it says our name.
        say("the phone says:", stuck)
        if "Dollop" in stuck: check(False, "never stuck: " + stuck)
        for want in ("Close app", "Wait", "OK"):
            b = next((box(n) for n in out if n.get("text") == want), None)
            if b: tap((b[0] + b[2]) / 2, (b[1] + b[3]) / 2); time.sleep(2.5); break
    return []
def box(n): return list(map(int, re.findall(r"-?\d+", n["bounds"])))
def find(text, exact=False):
    t = text.lower(); best = None
    for n in nodes():
        for v in (n.get("text", ""), n.get("content-desc", "")):
            if v and (v.lower() == t or not exact and t in v.lower()):
                b = box(n); area = (b[2] - b[0]) * (b[3] - b[1])
                if area > 0 and (best is None or area < best[1]): best = (b, area)
    return best[0] if best else None
def tap(x, y): sh("input", "tap", str(int(x)), str(int(y)))
def beside(a, b):
    """The place across the screen that is furthest away from everybody who could get in the way of a finger on its way up from a to b."""
    near = [w for w in windows() if w[2] - w[0] > 60 and w[1] - 200 < a and w[3] + 60 > b]
    return max((W * k for k in (0.5, 0.3, 0.7, 0.12, 0.88)), key=lambda x: min((max(w[0] - x, x - w[2]) for w in near), default=0))
def pull(a, b):
    """Pulls the page up under a finger, from one height to another.
    The phone's own command waits after every step until the app has dealt with it, and lifts the finger when the time is up. With less time than a
    slow emulator needs for one picture nothing would move at all; a real finger never waits. And whoever walks into the finger is picked up and
    stays where the finger lets go, as it should be. The page has not been touched then, so it is its turn again."""
    for _ in range(4):
        x = beside(a, b); there = lambda: sum(d[0] <= x <= d[2] and d[1] <= b <= d[3] for d in dolls()); before = there()
        sh("input", "swipe", *(str(int(v)) for v in (x, a, x, b)), "1500"); time.sleep(1)
        if there() <= before: return
        say("a doll walked into the finger")
def scroll(what):
    """Swipes up beside the dolls and checks that the page followed."""
    a = {n.get("text"): box(n)[1] for n in nodes() if n.get("text")}; pull(H * 0.72, H * 0.3)
    b = {n.get("text"): box(n)[1] for n in nodes() if n.get("text")}; both = [k for k in a if k in b]
    check(any(a[k] - b[k] > 40 for k in both) or not both, what + " scrolls")
def press(text, must=True, wait=0.8, exact=False):
    b = find(text, exact)
    if b is None:
        if must: check(False, f"find “{text}”"); say("on screen:", [n.get("text") or n.get("content-desc") for n in nodes() if n.get("text") or n.get("content-desc")][:60])
        return False
    # A doll or its bubble in front of it would take the tap. Then there is room beside it, or in a moment.
    y = (b[1] + b[3]) / 2; free = []
    for _ in range(8):
        w = windows(); free = [x for x in (b[0] + (b[2] - b[0]) * k for k in (0.5, 0.25, 0.75)) if not any(o[0] <= x <= o[2] and o[1] <= y <= o[3] for o in w)]
        if free: break
        time.sleep(0.7)
    tap(free[0] if free else (b[0] + b[2]) / 2, y); time.sleep(wait); return True

def windows():
    """Frames of our floating windows: {(left, top, right, bottom)}."""
    d = sh("dumpsys", "window", "windows"); out = []
    for part in re.split(r"\n\s*Window #\d+ ", d)[1:]:
        if not re.search(r"ty=(APPLICATION_OVERLAY|2038)\b", part) or PKG not in part.split("\n", 3)[0] + part[:1500]: continue
        m = re.search(r"(?:\sframe=|mFrame=)\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", part)
        if m: out.append(tuple(map(int, m.groups())))
    return out
def dolls(seen=None):
    """The windows of the dolls: portrait-shaped and not tiny. Looks a few times, or only among the windows that have been seen already."""
    for _ in range(6 if seen is None else 1):
        w = [b for b in (windows() if seen is None else seen) if b[2] - b[0] > 60 and 1.0 < (b[3] - b[1]) / max(1, b[2] - b[0]) < 1.6 and b[2] - b[0] < W * 0.6]
        if w or seen is not None: return w
        time.sleep(0.4)
    return []
def doll(seen=None):
    """The one that stands lowest."""
    return max(dolls(seen), key=lambda b: b[1], default=None)
def spot(b):
    """Where the feet are, to the pixel. A window is 64 by 88 dots with the feet at 78, or 112 by 124 with the feet at 108 while the doll swings something big."""
    big = abs((b[2] - b[0]) / (b[3] - b[1]) - 112 / 124) < 0.01; return round((b[0] + b[2]) / 2), round(b[3] - (16 / 112 if big else 10 / 64) * (b[2] - b[0]))
HEAD = 40
def gap():
    """How far the lowest bubble keeps above the feet of the doll that says it, in dots of the doll. Its window is 64 by 88 of them, with the feet at 78.
    Everything comes from one look at the screen: when there were two, a doll that began to hop in between was taken for its own bubble. While a doll
    drops, its bubble is one picture ahead of it, and here a picture takes a while. So a bubble only counts as too low if it stays there."""
    g = None
    for k in range(4):
        if k: time.sleep(0.5)
        seen = windows(); d = doll(seen)
        if not d: continue
        if abs((d[2] - d[0]) / (d[3] - d[1]) - 64 / 88) > 0.01: return None
        k = (d[3] - d[1]) / 88; b = [w[3] for w in seen if (round((w[2] - w[0]) / k), round((w[3] - w[1]) / k)) not in ((64, 88), (112, 124)) and w[2] - w[0] > 60 and w[0] < d[2] and w[2] > d[0] and w[3] <= d[3]]
        g = round((d[3] - 10 * k - max(b)) / k, 1) if b else None
        if g is None or g >= HEAD: return g
    return g
def feet(b): return (b[0] + b[2]) / 2, b[3] - (b[3] - b[1]) * 0.3
def still():
    """A doll that has come to rest, so that a finger can hit it."""
    a = doll()
    for _ in range(8):
        time.sleep(0.4); b = doll()
        if a and b and abs(a[0] - b[0]) < 6 and abs(a[1] - b[1]) < 6: return b
        a = b
    return a
def out(): return (re.search(r"([\w, ]+?) (?:is|are) out\b", sh("dumpsys", "notification", "--noredact")) or [None, ""])[1].strip()
def carry(b, x, y, ms=600):
    """Picks a doll up and lets go of it somewhere else."""
    sh("input", "swipe", *(str(int(v)) for v in (*feet(b), x, y, ms)))
def log(what): return [l for l in sh("logcat", "-d", "-s", "dolls", t=30).splitlines() if what in l]
def free(t=45):
    """Waits until the doll has done everything it was asked for."""
    def idle(): l = [x.rstrip() for x in log(": ") if x.rstrip().endswith((": busy", ": free"))]; return not l or l[-1].endswith("free")
    return until(idle, t)
def until(ok, seconds=12, step=0.7):
    """Waits for something to become true, for as long as it is allowed to take."""
    end = time.time() + seconds
    while True:
        if ok(): return True
        if time.time() > end: return False
        time.sleep(step)
def keys(): return "mInputShown=true" in sh("dumpsys", "input_method")
def running(): return "DollService" in sh("dumpsys", "activity", "services", PKG)
def ordering(text): return f"am start-foreground-service -n {PKG}/.stage.DollService -a say --ez seen true --es text {shlex.quote(text)}"
def order(text): return sh(ordering(text))
def front(): return sh("dumpsys", "activity", "activities").split("ResumedActivity", 1)[-1][:300].lower()
def crashes(): return adb("logcat", "-d", "-b", "crash", t=30)
def strip(name, n=6, gap=0.25, width=230, first=None, lead=0.0, later=False):
    """Several moments side by side, evenly spaced: the phone takes them itself. [first] is a command that sets things off, [lead] seconds ahead.
    Fetching them takes half a minute on a slow emulator. [later]: gives back a function that does it, for when there is no hurry any more."""
    sh((f"({first}) >/dev/null 2>&1 & sleep {lead}; " if first else "") + f"i=0; while [ $i -lt {n} ]; do screencap /data/local/tmp/b$i.raw & i=$((i+1)); sleep {gap}; done; wait")
    def fetch():
        ims = []
        for i in range(n):
            b = adb("exec-out", "cat", f"/data/local/tmp/b{i}.raw", raw=True, t=30)
            try: w, h = int.from_bytes(b[0:4], "little"), int.from_bytes(b[4:8], "little"); im = Image.frombytes("RGBX", (w, h), b[len(b) - w * h * 4:]).convert("RGB")
            except Exception as e: say("no picture:", e); im = Image.new("RGB", (W, H))
            ims.append(im.resize((width, round(im.height * width / im.width)), Image.LANCZOS))
        sh("rm -f /data/local/tmp/b*.raw")
        o = Image.new("RGB", (width * n + 4 * (n - 1), ims[0].height)); [o.paste(i, (k * (width + 4), 0)) for k, i in enumerate(ims)]; emit(name, o, width=o.width)
    if later: return fetch
    fetch()
def rest(): return [int(x) for x in re.findall(r"TOTAL(?: PSS)?:?\s+(\d+)", sh("dumpsys", "meminfo", PKG))[:1]]
def cpu(what, seconds=4):
    """Share of one core used by the app, and by which of its threads."""
    pid = sh("pidof", PKG).split()
    if not pid: return say("cpu,", what, "not running")
    def ticks():
        out = {}
        for l in sh(f"cat /proc/{pid[0]}/task/*/stat").splitlines():
            m = re.match(r"(\d+) \((.*)\) (.*)", l)
            if m: f = m[3].split(); out[m[1]] = (m[2], int(f[11]) + int(f[12]))
        return out
    a = ticks(); t = time.time(); time.sleep(seconds); b = ticks(); t = time.time() - t
    d = sorted(((n - a.get(k, ("", 0))[1]) / t, name) for k, (name, n) in b.items())[::-1]
    say(f"cpu, {what}: {sum(x[0] for x in d):.0f} %  (" + ", ".join(f"{n} {v:.0f}" for v, n in d[:5] if v >= 1) + ")")

say("Android", SDK, f"{W}x{H}", "density", sh("wm", "density").strip())
adb("root"); time.sleep(2); adb("wait-for-device")
say(adb("install", "-r", "-g" if BRIEF else "-r", APK, t=300).strip()[-200:])
sh("logcat", "-c"); sh("settings", "put", "secure", "show_ime_with_hard_keyboard", "0"); sh("cmd", "statusbar", "collapse")

# ---- First start -----------------------------------------------------------------------------------------
if BRIEF: sh("appops", "set", PKG, "SYSTEM_ALERT_WINDOW", "allow")
t0 = time.time(); say(sh("am", "start", "-W", "-a", "android.intent.action.MAIN", "-c", "android.intent.category.LAUNCHER", "-n", f"{PKG}/.Look_dollop_pom").strip()[-160:]); time.sleep(3)
shot("welcome-1"); check(find("Start with") is not None, "welcome page is there")
press("Next doll"); shot("welcome-next", 0.6); press("Previous doll")
press("Start with", wait=1.4); shot("welcome-2")
if BRIEF: press("Next", exact=True)
else:
    press("Open the switch", wait=2.5); shot("overlay-page"); sh("appops", "set", PKG, "SYSTEM_ALERT_WINDOW", "allow"); time.sleep(3.5); shot("overlay-back")
    if find("Lend") is None: sh("input", "keyevent", "4"); time.sleep(2); shot("overlay-back-2")
time.sleep(1); shot("welcome-3")
if find("Allow the microphone"):
    press("Allow the microphone", wait=1.5); shot("mic-question")
    if not press("While using the app", must=False, wait=2.5): press("Allow", must=False, wait=2.5)
else: press("Next", must=False, exact=True, wait=1.5)
shot("welcome-4", 1)
press("Not now", must=False, wait=1.5) or press("Next", must=False, exact=True, wait=1.5); shot("welcome-5")
press("Not now", must=False, wait=1.5) or press("Next", must=False, exact=True, wait=1.5); shot("welcome-6")
press("All done", wait=2.5); shot("home-1"); time.sleep(2); check(find("Allow", exact=True) is not None or find("Dolls on screen") is not None, "the welcome ends at home")
if find("Allow", exact=True): press("Allow", exact=True, wait=1.5); shot("home-2"); sh("input", "keyevent", "4"); time.sleep(1.2)
check(running(), "dolls are out after the welcome")

# ---- On the home screen ----------------------------------------------------------------------------------
sh("input", "keyevent", "3"); time.sleep(2.5); shot("out-1"); say("windows", windows()); cpu("one doll about")
b = doll()
if check(b is not None, "a doll is standing on the home screen"):
    strip("tap", 6, 0.35, first=f"input tap {int((b[0] + b[2]) / 2)} {int(b[3] - (b[3] - b[1]) * 0.3)}"); say("windows", windows()); time.sleep(5)
    # Put down in mid-air, it stays exactly there.
    # Somebody who is on the move can be missed; the swipe then opens the launcher's drawer, which goes away again.
    for k in range(3):
        b = still() or doll() or b; x, y = feet(b); strip("put", 5, 0.4, first=f"input swipe {int(x)} {int(y)} {int(W * 0.5)} {int(H * 0.35)} 700", lead=0.9); time.sleep(1.5); a = doll()
        if a is None or a[3] < H * 0.55: break
        sh("input", "keyevent", "3"); time.sleep(2)
    if check(a is not None and a[3] < H * 0.55, "it is where the finger let go"):
        time.sleep(9); c = doll(); say("put down at", spot(a), "and later at", c and spot(c)); check(c is not None and abs(spot(c)[0] - spot(a)[0]) < 5 and abs(spot(c)[1] - spot(a)[1]) < 5, "it stays exactly where it was put"); shot("after-put")
    # With doll physics it falls, gets hurt and cries; bothered too often, somebody else takes over.
    order("doll physics on"); time.sleep(3.5); b = doll() or b; x, y = feet(b)
    strip("fall", 7, 0.45, first=f"input swipe {int(x)} {int(y)} {int(W * 0.5)} {int(H * 0.25)} 500", lead=0.75); time.sleep(1.5); a = doll(); check(a is not None and a[3] > H * 0.75, "with physics it falls to the ground"); shot("after-fall")
    first = out(); say("out:", first)
    for k in range(12):
        b = still()
        if b is None or out() != first: break
        carry(b, W * (0.35 + 0.3 * (k % 2)), H * 0.3, 400); time.sleep(1.4)
        if k == 2: shot("fed-up")
    shot("stand-in"); check(until(lambda: out() not in ("", first)), "after too much of that somebody else takes over"); say("out:", out()); time.sleep(4.5); shot("stand-in-clock")
    sh("am", "start", "-n", f"{PKG}/.MainActivity", "--es", "go", "dolls"); time.sleep(3); shot("on-break"); check(find("Back in 4:") is not None or find(", 4:") is not None, "the break is five minutes long"); sh("input", "keyevent", "3"); time.sleep(1.5)
    order("doll physics off"); time.sleep(3); order("call " + first + " back"); time.sleep(4); say("out:", out())
    b = doll() or b; x, y = (b[0] + b[2]) / 2, b[3] - (b[3] - b[1]) * 0.3
    sh(f"input tap {int(x)} {int(y)} & sleep 0.09; input tap {int(x)} {int(y)}; wait"); time.sleep(2.0); shot("menu"); say("windows", windows()); sh("input", "tap", str(W // 2), str(int(H * 0.3))); time.sleep(1)
    b = doll() or b; x, y = (b[0] + b[2]) / 2, b[3] - (b[3] - b[1]) * 0.3
    sh("input", "swipe", str(int(x)), str(int(y)), str(int(x)), str(int(y)), "700"); time.sleep(0.7); shot("listening"); time.sleep(6); shot("listening-after")

# ---- Commands --------------------------------------------------------------------------------------------
# The settings make a list of everything in them when their search is opened for the first time. That takes a while here, and until then nothing is found.
if not BRIEF: sh("am", "start", "-a", "android.settings.APP_SEARCH_SETTINGS"); time.sleep(4); shot("settings-search"); sh("input", "keyevent", "3"); time.sleep(1.5)
gaps = []
for i, (what, wait) in enumerate([("dance", 1.5), ("set a timer for 8 seconds", 1.6), ("tell me a joke", 1.4), ("add milk and eggs to my list", 1.4), ("wear a party hat", 1.4), ("how old are you", 1.4), ("start a stopwatch", 2.2), ("rock paper scissors", 1.6), ("rock", 2.8), ("take milk off my list", 1.4), ("find my phone", 1.5), ("stop", 1.0), ("count down from 20", 3.0), ("stop", 1.0),
        ("what's the weather in Paris", 5.0), ("how much is 20 dollars in euros", 4.0), ("who was Ada Lovelace", 5.0), ("what's in the news", 5.0), ("please help me plan a small birthday party", 5.0), ("tell me a joke instead", 2.0), ("torch jalao aur gaana bajao", 3.0)] if not BRIEF else [("dance", 1.5), ("set a timer for 8 seconds", 1.6), ("what's the weather in Paris", 5.0)]):
    r = order(what)
    if "Error" in r or "Exception" in r: say(r.strip()[-300:])
    time.sleep(wait); shot("do-" + re.sub(r"\W+", "-", what)); gaps.append(gap()); time.sleep(3.5 if "timer" not in what else 7); 
    if "timer" in what: shot("timer-rings"); sh("input", "tap", *map(str, (lambda b: (int((b[0] + b[2]) / 2), int(b[3] - (b[3] - b[1]) * 0.3)))(doll() or (0, 0, W, H)))); time.sleep(1.5)
say("bubbles above the feet, in dots:", gaps); check(all(g is None or g >= HEAD for g in gaps), "bubbles leave the doll's head free")
check(free(90), "everything has been worked off"); order("open settings"); time.sleep(4); shot("do-open-settings"); check(until(lambda: "settings" in front(), 15), "“open settings” opens the settings"); free()

# Something it does not know: it asks, takes the answer, does it, and knows it the next time.
n = len(log("asks back")); sh("input", "keyevent", "3"); time.sleep(1.5); order("flurble the wotsit"); until(lambda: len(log("asks back")) > n, 30); time.sleep(1.5); shot("asks-back"); check("settings" not in front(), "it asks before it does anything"); order("open settings"); time.sleep(4.5); shot("asks-answered"); check(until(lambda: "settings" in front(), 15), "the answer is carried out"); free()
sh("input", "keyevent", "3"); time.sleep(2.5); order("flurble the wotsit"); time.sleep(4.5); shot("asks-learned"); check(until(lambda: "settings" in front(), 15), "and it is remembered"); free()
# A message goes out from here, without opening anything. Android asks once whether that is all right.
def texts(): return sh("content", "query", "--uri", "content://sms", "--projection", "address:type:body").strip()
sh("input", "keyevent", "3"); time.sleep(1.5); order("text 5551234 I am running late"); time.sleep(4); shot("text-asks"); b = find("Allow", exact=True)
# The brief test installs the app with everything allowed, so there is nothing left to ask.
if BRIEF: check(b is None, "Android does not ask again for what is allowed")
elif check(b is not None, "Android asks whether texts may be sent"): tap((b[0] + b[2]) / 2, (b[1] + b[3]) / 2)
time.sleep(5); shot("text-sent"); say("messages on the phone:", texts()[-300:]); check(until(lambda: re.search(r"5551234, type=2, body=I am running late", texts())), "the message is sent"); check("messaging" not in front(), "no other app opens for it")
order("message 5551234 that dinner is ready and then go home"); time.sleep(5); say("messages on the phone:", texts()[-300:]); check("Dinner is ready" in texts(), "the next one goes out without a question")

# ---- Ears and voice --------------------------------------------------------------------------------------
# People talk to a doll, and while they do its voice gets ready. Orders sent from here skip that, and on a slow emulator
# the answer was there before the voice was. Then it is asked once more, and this time it has to be heard.
if not log("speaking after"):
    say("the voice was late, asking again"); until(lambda: log("voice ready") or log("no voice"), 60, 2); free()
    order("flurble the gizmo"); until(lambda: log("speaking after"), 30); until(lambda: log(" heard "), 20); shot("asks-late"); order("never mind"); time.sleep(3)
check(bool(log("speaking after")), "what is unclear is asked in real words"); check(bool([l for l in log(" heard ") if not l.split(" heard ")[1].startswith("0.0")]), "and it really comes out of the loudspeaker"); say(*[l.split("dolls   :")[-1].strip() for l in log(" heard ")[-4:]]); say("voice:", *[l.split("dolls   :")[-1].strip() for l in log("voice ready")[-1:] + log("speaking after")[-3:]])
# One doll calls another with the speaking voice, and the ears have to notice it. No microphone is needed for that.
def echoing(text, more=""): return f"am start-foreground-service -n {PKG}/.stage.DollService -a echo --ez seen true --es text {shlex.quote(text)} {more}"
def echo(text, more=""): return sh(echoing(text, more))
sh("input", "keyevent", "3"); time.sleep(1.5); name = re.split(r", | and ", out())[0]; say("calling", name)
# Before Android 10 it is off until somebody switches it on, because no other app could use the microphone then.
for k in range(3 if SDK >= 29 else 0):
    echo(f"Hey {name}!")
    if until(lambda: log(": called "), 14): break
time.sleep(1); shot("called"); check(bool(log(": called ")) or SDK < 29, "“Hey …” and its name wakes a doll"); say("ears:", *[l.split(":", 3)[-1].strip() for l in log("ears:") + log("called")][-14:]); time.sleep(10); shot("called-after")
# With earphones in they chat.
n = len(log("speaking after")); echo("", "--ez earphones true"); time.sleep(8); shot("earphones"); order("I am so hungry"); time.sleep(3.5); shot("chat"); check(until(lambda: len(log("speaking after")) > n, 15), "with earphones in it talks"); time.sleep(5)
n = len(log("speaking after")); order("what time is it"); time.sleep(3); shot("chat-time"); check(until(lambda: len(log("speaking after")) > n, 25), "and says its answers aloud"); echo(""); time.sleep(4)
say("not well:", *[l for l in log("no ears") + log("no voice") + log("talking")][:3]); cpu("waiting for its name")

# ---- Hands -----------------------------------------------------------------------------------------------
def said(text): return text in sh("dumpsys", "notification", "--noredact")
def last(what, n=1): return [l.split("dolls   :")[-1].strip() for l in log(what)[-n:]]
def hands(on):
    if on: sh("settings", "put", "secure", "enabled_accessibility_services", f"{PKG}/{PKG}.hands.HandsService"); sh("settings", "put", "secure", "accessibility_enabled", "1"); time.sleep(3)
    else: sh("settings", "put", "secure", "accessibility_enabled", "0"); sh("settings", "delete", "secure", "enabled_accessibility_services"); time.sleep(1)
if not BRIEF:
    hands(True)
    check("HandsService" in sh("dumpsys", "accessibility"), "the hands service runs")
    order("open settings"); time.sleep(3.5); order("show numbers"); time.sleep(2.2); shot("hands-numbers"); strip("hands-tap", 6, 0.6, first=ordering("tap display")); time.sleep(4); shot("hands-tapped"); check(find("Brightness level") is not None, "“tap display” opens the display page")
    order("go back"); time.sleep(2); order("show numbers"); time.sleep(1.5); order("scroll down"); time.sleep(2); shot("hands-scrolled"); order("go home"); time.sleep(2.5); shot("hands-home")
    check("launcher" in sh("dumpsys", "activity", "activities").split("ResumedActivity", 1)[-1][:300].lower(), "“go home” goes home")
    # Several things in one breath, and a word to stop halfway.
    sh("input", "keyevent", "3"); time.sleep(2); order("open the clock and then go home"); time.sleep(9); shot("two-steps"); check("launcher" in front(), "“… and then go home” does both")
    order("count down from 20 and then open settings"); time.sleep(4); order("stop"); time.sleep(4); shot("stopped"); check("settings" not in front(), "“stop” ends everything that was still to come")
    sh("setprop", "log.tag.dolls", "DEBUG")
    # Finding the way through an app nobody has explained: open it, find the search, write, take the first of what comes up.
    def labels(n=40): return [t for t in (x.get("text") or x.get("content-desc") for x in nodes()) if t][:n]
    sh("input", "keyevent", "3"); time.sleep(1.5); order("search settings for dark theme and open the first result, then go home"); time.sleep(7); shot("searched"); check(until(lambda: "launcher" in front(), 40), "searches inside an app, takes the first result and goes on"); shot("searched-done")
    did = [l.split("dolls   :")[-1].strip() for l in log("step ")[-12:]]; say("steps:", *did, sep="\n   "); check(any("picked in" in l for l in did[-4:]), "something was picked from the results")
    # Nothing fits: numbers come up, and it asks. What it does is read from its log: looking at the page from outside would take its hands away for a moment.
    order("open the one about purple elephants"); check(until(lambda: log("step asks about Pick"), 45), "nothing fits, so it asks which number"); time.sleep(1.5); shot("which-number"); order("skip it"); time.sleep(3)
    # Whoever goes on talking is not kept waiting by a question, and a search that finds nothing is no reason for one.
    asked = len(log("step asks")); order("open the one about purple elephants"); time.sleep(0.6); order("go home"); check(until(lambda: "launcher" in front(), 30), "a question does not hold up the next command"); shot("question-passed"); free()
    order("search settings for qqzzxx and open the first result, then go home"); time.sleep(6); shot("nothing-found"); check(until(lambda: "launcher" in front(), 40), "a search without results does not hold anything up"); say("questions meanwhile:", len(log("step asks")) - asked); free()
    # The dark theme of the phone itself, found on the page where it lives.
    def dark(): return "yes" in sh("cmd", "uimode", "night").lower()
    order("turn on dark mode"); time.sleep(4); shot("dark-page"); check(until(dark, 25), "the whole phone goes dark"); time.sleep(4); shot("dark"); order("switch to light mode"); check(until(lambda: not dark(), 30), "and light again"); time.sleep(3)
    # A website, searched by hand in the browser. The first two lines keep Chrome from introducing itself.
    sh("echo 'chrome --disable-fre --no-default-browser-check --no-first-run' > /data/local/tmp/chrome-command-line"); sh("am", "set-debug-app", "--persistent", "com.android.chrome")
    if "com.android.chrome" in sh("pm", "list", "packages"):
        n = len(log("step did Search")); order("open wikipedia.org and search for red panda"); time.sleep(9); shot("website"); ok = until(lambda: len(log("step did Search")) > n, 60); time.sleep(6); shot("website-searched"); check(ok and any("red panda" in l.lower() for l in labels(80)) and any(b in front() for b in ("chrome", "quicksearchbox")), "searches a website"); say("on the page:", labels(24))
    # Two pretend apps (tools/standin) have everything in the way that real ones do. They write down what is pressed.
    def pressed(): return [l.split("standin :")[-1].strip() for l in sh("logcat", "-d", "-s", "standin", t=30).splitlines() if "standin" in l and "beginning" not in l]
    if all(map(os.path.exists, ("chat.apk", "films.apk"))):
        for a in ("chat.apk", "films.apk"): adb("install", "-r", a, t=120)
        sh("input", "keyevent", "3"); time.sleep(6); order("send a WhatsApp message to 5551234 saying the robot says hi and then go home"); time.sleep(3.5); shot("whatsapp")
        check(until(lambda: any(l.startswith("sent to 5551234: The robot says hi") for l in pressed()), 45), "a WhatsApp message goes out by itself"); check(until(lambda: "launcher" in front(), 20), "and then it goes on"); shot("whatsapp-sent")
        # In somebody's chat, words are for that somebody, and they are sent instead of only being written.
        order("send a WhatsApp message to 5551234 saying are you there"); until(lambda: any("Are you there" in l for l in pressed()), 45); free(); order("write a message that I will be there at five"); check(until(lambda: any(l.startswith("sent to 5551234: I will be there at five") for l in pressed()), 30), "“write a message” in an open chat really sends one"); shot("chat-message")
        sh("input", "keyevent", "3"); time.sleep(1.5); order("play the lantern keepers on Hotstar"); check(until(lambda: log("step asks about Watch"), 45), "“Who's watching?” is a question for the person"); time.sleep(1.5); shot("film-who"); order("Mia")
        done = until(lambda: any(l.startswith("playing ") for l in pressed()), 75); shot("film-playing"); check(done and any(l.startswith("playing The lantern keepers · Film") for l in pressed()), "gets past the offer, searches, picks the film itself and presses play")
        check(until(lambda: "skipped the ad" in pressed(), 25), "skips the advertisement"); shot("film-skipped"); say("pressed:", *pressed(), sep="\n   "); check(not any(l.startswith("wrong") for l in pressed()), "nothing else was pressed"); order("stop"); time.sleep(1)
        sh("am", "force-stop", "in.startv.hotstar"); logged = len(pressed()); order("open downloads on Hotstar"); check(until(lambda: log("step asks about Part"), 40), "asks again who is watching"); order("Ben"); check(until(lambda: "tab Downloads" in pressed()[logged:], 40), "finds the downloads in an app"); shot("film-downloads")
        many = len(re.findall(r"\* Recent #", sh("dumpsys", "activity", "recents", t=30))); before = len(log("step did Hand")); order("close all apps"); done = until(lambda: len(log("step did Hand")) > before, 40); time.sleep(1.5); left = len(re.findall(r"\* Recent #", sh("dumpsys", "activity", "recents", t=30))); shot("all-closed"); say("apps in the list before and after:", many, left); check(done and left < many, "“close all apps” clears the list")
        for a in ("com.whatsapp", "in.startv.hotstar"): adb("uninstall", a, t=60)
    # What the real thing looks like, if it is on this phone. It changes all the time, so this is no test.
    apps = sh("pm", "list", "packages"); say("players:", [p for p in ("com.google.android.youtube", "com.google.android.apps.youtube.music", "com.spotify.music") if p in apps])
    if "com.google.android.youtube\n" in apps:
        sh("input", "keyevent", "3"); time.sleep(1.5); order("play rain sounds on YouTube"); time.sleep(9); shot("youtube"); until(lambda: log("step did Start"), 30); shot("youtube-2"); say("on the page:", labels(30)); say("steps:", *[l.split("dolls   :")[-1].strip() for l in log("step ")[-6:]], sep="\n   "); order("stop"); time.sleep(2)
    sh("input", "keyevent", "3"); time.sleep(1)
    # Dolls step out of the picture for a screenshot.
    order("take a screenshot"); time.sleep(4.5); f = sh("ls -t /sdcard/Pictures/Screenshots/* /sdcard/DCIM/Screenshots/* 2>/dev/null | head -1").strip()
    if check(f.startswith("/sdcard"), "a screenshot was taken"):
        try: emit("screenshot-file", Image.open(io.BytesIO(adb("exec-out", "cat", f"'{f}'", raw=True, t=30))).convert("RGB"))
        except Exception as e: say("no picture:", e)
    sh("settings", "put", "secure", "show_ime_with_hard_keyboard", "1")
    sh("input", "keyevent", "3"); time.sleep(1); sh("am", "start", "-a", "android.intent.action.SENDTO", "-d", "sms:5557777"); time.sleep(4)
    b = find("Text message") or find("SMS") or find("Message"); 
    if b: tap((b[0] + b[2]) / 2, (b[1] + b[3]) / 2)
    time.sleep(3); shot("keyboard"); order("type hello from up here"); time.sleep(4); shot("keyboard-typed"); say("in the app for texts:", [(n.get("class", "")[-12:], (n.get("text") or n.get("content-desc") or n.get("resource-id", ""))[:28], n.get("clickable")) for n in nodes() if n.get("text") or n.get("content-desc") or n.get("resource-id")][:26]); sh("input", "keyevent", "4"); sh("input", "keyevent", "3"); time.sleep(1.5); sh("settings", "put", "secure", "show_ime_with_hard_keyboard", "0")
    hands(False)

# ---- Skydive Mode ----------------------------------------------------------------------------------------
# The ears never close, the screen is followed all the time, and the doll flies to what it presses. Nothing here may look at the
# page from outside, because that takes its hands away for a moment. What happens is read from its log.
sh("setprop", "log.tag.dolls", "DEBUG"); sh("input", "keyevent", "3"); time.sleep(1.5); hands(True); free()
# While music or a film is playing, the dolls keep their ideas to themselves.
sh("input", "keyevent", "127")
film = strip("rocket-on", 9, 0.55, first=ordering("turn on skydive mode"), later=True); check(until(lambda: log("rockets on"), 15), "“turn on skydive mode” brings the rockets")
# The first suggestion comes a few seconds later, and nobody waits for an answer for ever. So that goes first, and the pictures after it.
if check(until(lambda: log("suggests an app"), 40), "it comes up with an app"):
    time.sleep(1); n = len(log("step did Open")); shot("rocket-suggests"); order("yes"); check(until(lambda: len(log("step did Open")) > n, 25), "a yes is enough to open it"); time.sleep(2.5); shot("rocket-suggested")
film()
# Every phone has another home screen. The doll has to recognise it, find the app's own picture there or among all apps, and press that.
for app in ("YouTube", "Settings", "Camera"):
    sh("input", "keyevent", "3"); time.sleep(2); free(); n = len(log("its picture is")); film = strip("rocket-opens-" + app.lower(), 8, 0.35, first=ordering("open " + app), later=True)
    # An app that is opened for the first time may have a question of Android's in front of it.
    check(until(lambda: len(log("its picture is")) > n, 15) and until(lambda: any(w in front() for w in (app.lower(), "permission")), 10), f"it flies to the picture of {app} and presses it"); say(app + ":", *last("its picture is"), *last("flight:"), front()); film(); free()
check(until(lambda: said("Skydive Mode:"), 15), "the note says that they listen"); shot("rocket-ready"); say("windows", windows())
sh("input", "keyevent", "3"); time.sleep(2); free(); cpu("listening and looking all the time", 6)
# Spoken into its ears by another doll: no name, no finger, no microphone needed.
for words in ("Open the settings.", "Please open the settings now.", "Open settings."):
    echo(words)
    if until(lambda: "settings" in front(), 40): break
check("settings" in front(), "an order without a name is heard and carried out"); say("ears:", *last("scribe:", 4), *last("overheard", 4), sep="\n   "); free()
n = len(log("flight:")); strip("rocket-flies", 9, 0.28, first=ordering("tap display"), lead=0.1); check(until(lambda: len(log("flight:")) > n, 15), "the doll flies to the button"); time.sleep(1.5); shot("rocket-pressed"); order("go back"); free(); order("scroll down"); free(); time.sleep(1)
def verdict(): l = [x.split("dolls   :")[-1].strip() for x in log("overheard")]; return next((l[i - 1] for i in range(len(l) - 1, 0, -1) if re.search("literally|anything", l[i], re.I)), "")
for _ in range(3):
    echo("You could literally do anything.")
    if until(verdict, 30): break
    say("not heard. What went on:", *[re.sub(r"^\S+ (\S+) .*?dolls\s*:", r"\1", l)[:170] for l in log("") if "dolls" in l][-45:], sep="\n   ")
say("heard:", *last("overheard", 2)); check("not for us" in verdict(), "what is no order is left alone")
order("show me the search button"); time.sleep(1.2); shot("rocket-shows"); free(); say("flights:", *last("flight:", 8)); check(bool(log("flight:")) and not any("never" in l for l in last("flight:", 8)), "it always gets there")
order("go home"); free(); time.sleep(1); order("turn off skydive mode"); time.sleep(0.8); shot("rocket-off"); check(until(lambda: log("rockets off"), 15), "“turn off skydive mode” takes them off again"); check(until(lambda: not said("Skydive Mode:"), 15), "and the note says so"); time.sleep(3); say("not well:", *last("no scribe", 2), *last("no ear for", 2), *last("ears: ", 4), sep="\n   "); hands(False)

# ---- Tiles, shortcuts and Silent Mode --------------------------------------------------------------------
if not BRIEF:
    sh("input", "keyevent", "3")
    for t in ("SilentTile", "OutTile"): sh("cmd", "statusbar", "add-tile", f"{PKG}/.stage.{t}")
    time.sleep(1.5); sh("cmd", "statusbar", "click-tile", f"{PKG}/.stage.SilentTile"); time.sleep(2); check(said("Silent Mode:"), "the tile switches Silent Mode on")
    sh("cmd", "statusbar", "expand-notifications"); shot("shade", 1.5); sh("cmd", "statusbar", "expand-settings"); shot("shade-tiles", 1.5); sh("cmd", "statusbar", "collapse"); time.sleep(1)
    order("what time is it"); time.sleep(1.6); shot("silent-answer"); time.sleep(3); order("dance"); time.sleep(1.5); shot("silent-dance"); time.sleep(4)
    sh("am", "start", "-n", f"{PKG}/.stage.Blink", "-a", "quiet"); check(until(lambda: not said("Silent Mode:")), "the shortcut switches it off again")
    def flick():
        """Taps the tile while the panel is open, because Android only connects tiles to their apps then."""
        sh("cmd", "statusbar", "expand-settings"); time.sleep(2.5); sh("cmd", "statusbar", "click-tile", f"{PKG}/.stage.OutTile"); time.sleep(1.5); sh("cmd", "statusbar", "collapse"); time.sleep(4)
    flick(); check(until(lambda: not running()), "the tile sends everyone home"); flick(); check(until(running), "the tile calls them out again"); shot("back-out")
    sh("am", "startservice", "-n", f"{PKG}/.stage.DollService", "-a", "stop"); time.sleep(3); check(until(lambda: not running()), "the button in the notification sends everyone home")
    sh("am", "start", "-n", f"{PKG}/.stage.Blink"); time.sleep(2); check(until(running), "the shortcut calls them out"); time.sleep(2)

# ---- A party, naps and wandering -------------------------------------------------------------------------
# Meanwhile two commands wait for their time, by the phone's own alarm clock.
sh("input", "keyevent", "3"); time.sleep(1.5); order("open settings in 100 seconds"); first = time.time(); time.sleep(3); shot("later"); check("settings" not in front(), "a command with a time is not done at once")
if not BRIEF: time.sleep(3); order("open the clock in 130 seconds"); second = time.time(); time.sleep(4)
order("everyone come out"); time.sleep(4); shot("party"); cpu("four dolls"); say("memory kB", rest()); strip("party-moves", 6, 0.5)
order("go to sleep"); time.sleep(5); shot("naps"); cpu("all asleep")
order("wake up"); time.sleep(4)
check(until(lambda: "settings" in front(), max(5, first + 130 - time.time())), "it is done when its time has come"); shot("later-done"); sh("input", "keyevent", "3")
if not BRIEF:
    # The other one comes due with the phone put away: a note waits on the lock screen, and it is done once the phone is opened.
    sh("input", "keyevent", "223"); check(until(lambda: said("It’s time!"), max(5, second + 160 - time.time())), "a locked phone gets a note instead"); check("clock" not in front(), "nothing opens behind the lock")
    sh("input", "keyevent", "224"); time.sleep(1); shot("later-locked"); sh("wm", "dismiss-keyguard"); check(until(lambda: "clock" in front(), 15), "what waited is done once the phone is opened"); shot("later-unlocked"); sh("input", "keyevent", "3"); time.sleep(1.5)
if not BRIEF:
    for k in range(3): time.sleep(7); shot(f"wander-{k + 1}")
    sh("settings", "put", "system", "accelerometer_rotation", "0"); sh("settings", "put", "system", "user_rotation", "1"); sh("am", "start", "-a", "android.intent.action.SHOW_ALARMS"); time.sleep(4); shot("sideways"); sh("settings", "put", "system", "user_rotation", "0"); time.sleep(2)

# ---- The app's pages -------------------------------------------------------------------------------------
sh("am", "start", "-n", f"{PKG}/.Look_dollop_pom"); time.sleep(3); check(not keys(), "no keyboard until somebody wants to type"); press("Home", exact=True); shot("app-home")
# Commands can be typed as well.
if press("Type a command", wait=1.8):
    # In small pieces: Android throws keys away that are older than ten seconds, and a slow emulator takes longer than that for all of them.
    shot("typing"); [sh("input", "text", x) for x in ("open", "%sset", "tin", "gs")]; time.sleep(1.2); shot("typed"); press("Send", exact=True, wait=4); shot("typed-done"); check(until(lambda: "settings" in front(), 25), "a typed command is carried out")
    sh("am", "start", "-n", f"{PKG}/.Look_dollop_pom"); time.sleep(2.5)
# The way from the first page to the last, and the drop of glass that travels along.
b = find("Settings", exact=True)
if b: strip("change-page", 7, 0.13, first=f"input tap {(b[0] + b[2]) // 2} {(b[1] + b[3]) // 2}", lead=0.05); press("Home", exact=True, wait=1.6)
for name in ("Dolls", "Tricks", "Settings"):
    press(name, exact=True, wait=1.6); shot("app-" + name.lower()); cpu("page " + name, 3)
    if name != "Dolls": scroll("the page " + name); shot(f"app-{name.lower()}-2")
    if name == "Settings" and not BRIEF:
        # How far down it is depends on what stands above it.
        for _ in range(4):
            if find("Mumbling"): break
            pull(H * 0.7, H * 0.4)
        m = find("Mumbling"); percent = lambda: [n.get("text") for n in nodes() if re.fullmatch(r"\d+%", n.get("text", ""))]
        if check(m is not None, "the mumbling slider is in sight"):
            # A swipe that starts on the slider itself scrolls the page and leaves the volume alone.
            was = percent(); pull(m[3] + 60, m[3] - 440)
            after = find("Mumbling"); check(after is None or after[1] < m[1] - 40, "a swipe from a slider scrolls"); check(percent() in (was, []), "scrolling over a slider leaves it alone")
        shot("app-settings-3"); scroll("the page Settings"); shot("app-settings-4")
if not BRIEF:
    press("Home", exact=True, wait=1.5); other = "night" if find("Switch to night") else "day"; press("Switch to " + other, wait=2.5); shot("app-" + other); press("Dress up", wait=2); shot("app-dress"); press("Hats", must=False, wait=1); shot("app-hats"); sh("input", "keyevent", "4"); time.sleep(1.5)
    sh("am", "start", "-n", f"{PKG}/.MainActivity", "--es", "go", "type/wear\\ a\\ crown"); time.sleep(3); check(find("wear a crown") is not None, "words that were not understood come back to be corrected"); shot("app-correct"); sh("input", "keyevent", "4"); sh("input", "keyevent", "4"); time.sleep(1.5)
    sh("am", "start", "-n", f"{PKG}/.MainActivity", "--es", "go", "name"); time.sleep(3)
    if check(find("Poppet") is not None, "the page for name and icon opens"):
        shot("app-naming"); press("Poppet"); shot("app-naming-2"); press("Use this one", wait=1.5); sh("input", "keyevent", "4"); time.sleep(1); sh("input", "keyevent", "3"); time.sleep(3.5)
        on = [l for l in sh("cmd", "package", "query-activities", "--brief", "-a", "android.intent.action.MAIN", "-c", "android.intent.category.LAUNCHER").split() if PKG in l]; say("launcher entries", on)
        check(len(on) == 1 and "poppet" in on[0], "the new name reached the home screen"); check(running(), "the dolls survived the new name")
        x = str(int(beside(H * 0.6, H * 0.2))); sh("input", "swipe", x, str(int(H * 0.6)), x, str(int(H * 0.2)), "200"); shot("app-drawer", 2); sh("input", "keyevent", "3")

    # ---- After a restart ---------------------------------------------------------------------------------
    before = crashes(); adb("reboot"); time.sleep(10); adb("wait-for-device", t=200)
    for _ in range(60):
        if sh("getprop", "sys.boot_completed").strip() == "1": break
        time.sleep(3)
    adb("root"); time.sleep(3); adb("wait-for-device"); sh("wm", "dismiss-keyguard"); sh("input", "keyevent", "82")
    for _ in range(20):
        time.sleep(3)
        if running(): break
    check(running(), "dolls come back after a restart"); time.sleep(8); sh("input", "keyevent", "224"); sh("wm", "dismiss-keyguard"); time.sleep(2); sh("input", "keyevent", "3"); shot("after-boot", 4)
else: before = ""

sh("input", "keyevent", "3"); time.sleep(2); strip("goodbye", 6, 0.6, first=ordering("close yourself")); time.sleep(3); check(until(lambda: not running()), "“close yourself” shuts everything down"); check(PKG not in "".join(re.findall(r"\* Recent #\d+: Task[^\n]*", sh("dumpsys", "activity", "recents"))), "the app itself is closed too")
c = before + crashes(); print("===CRASHES"); print(c[-9000:]); print("===WARNINGS")
print("\n".join([l for l in adb("logcat", "-d", "-v", "brief", t=40).split("\n") if re.search(r"DollService|dolls\b.*(Exception|denied|leak)|WindowLeaked|ForegroundService|StrictMode|ANR in", l)][-60:]))
check(PKG not in c, "no crash"); check("ANR in " + PKG not in sh("logcat", "-d", "-b", "all", t=60), "never stuck")
say("done in", round(time.time() - t0), "s;", len(bad), "problems", bad)
sys.exit(1 if bad else 0)
