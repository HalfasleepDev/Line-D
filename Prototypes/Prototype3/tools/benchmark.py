# Large-file benchmark for Prototype 3 (Hirschberg LCS + SimHash shortlist).
#
#   python3 tools/benchmark.py [--p2 ../Prototype2/out]
#
# Builds big "old" files from real Java lines and applies edits while tracking where every
# line went (exact ground truth). Two scenarios:
#   light : ~5% random edits (modify / delete / insert)
#   heavy : light edits + 20% of 15-line blocks moved elsewhere, 30% of moved lines also edited
#           (this makes the whole-file step 3 do most of the work)
# Prototype 3 is run with the SimHash shortlist (K=12) and without it (K=0: every leftover pair
# is scored, as in Prototype 2) so the effect of SimHash is isolated. With --p2, Prototype 2 is
# also run under a small heap to compare memory.
import glob, os, random, re, subprocess, sys, time, xml.etree.ElementTree as ET

P2 = None
if "--p2" in sys.argv:
    P2 = sys.argv[sys.argv.index("--p2") + 1]
corpus_dir = "../Prototype1/src/main/java" if os.path.isdir("../Prototype1/src/main/java") else "testdata"
src = []
for f in sorted(glob.glob(os.path.join(corpus_dir, "**", "*.java"), recursive=True)):
    src += open(f).read().splitlines()


def modify(s):
    r = random.random()
    if r < 0.33:
        return s + " // edited"
    if r < 0.66:
        ids = re.findall(r'\b[a-z][A-Za-z0-9]{2,}\b', s)
        if ids:
            w = random.choice(ids)
            return s.replace(w, w + "New", 1)
    return s.replace(";", ", 1);", 1) if ";" in s else s + " x"


def build(n, heavy):
    old = (src * (n // len(src) + 1))[:n]
    new = [(i, l) for i, l in enumerate(old, 1)]
    if heavy:                                     # move 20% of 15-line blocks, edit 30% of moved lines
        blocks = [new[k:k + 15] for k in range(0, len(new), 15)]
        moved = [b for b in blocks if random.random() < 0.2]
        stay = [b for b in blocks if not any(b is m for m in moved)]
        for b in moved:
            b[:] = [(o, modify(t) if t.strip() and random.random() < 0.3 else t) for o, t in b]
            stay.insert(random.randrange(len(stay) + 1), b)
        new = [x for b in stay for x in b]
    for _ in range(n // 20):                      # ~5% light edits everywhere
        k = random.randrange(len(new)); op = random.random()
        if op < 0.33 and new[k][1].strip():
            new[k] = (new[k][0], modify(new[k][1]))
        elif op < 0.66:
            del new[k]
        else:
            new.insert(k, (-1, "        int added%d = compute(%d);" % (k, k)))
    truth = {i: -1 for i in range(1, n + 1)}
    for j, (o, _) in enumerate(new, 1):
        if o > 0:
            truth[o] = j
    open("/tmp/b_old.java", "w").write("\n".join(old) + "\n")
    open("/tmp/b_new.java", "w").write("\n".join(t for _, t in new) + "\n")
    return truth


def run(cp, extra, heap="-Xmx3g"):
    t0 = time.time()
    quiet = [] if cp == P2 else ["--quiet"]       # Prototype 2 has no --quiet option
    p = subprocess.run(["java", heap, "-cp", cp, "Main"] + quiet + extra +
                       ["/tmp/b_old.java", "/tmp/b_new.java", "/tmp/b.xml"], capture_output=True, text=True)
    secs = time.time() - t0
    if p.returncode != 0:
        return None, secs, ("OutOfMemoryError" if "OutOfMemory" in p.stderr else p.stderr.strip()[-120:])
    got = {int(e.get('old')): int(e.get('new')) for e in ET.parse('/tmp/b.xml').getroot().iter('line')}
    return got, secs, p.stdout


print(f"corpus: {corpus_dir} ({len(src)} lines)")
random.seed(11)
for scenario, n in (("light", 5000), ("light", 20000), ("heavy", 5000), ("heavy", 20000)):
    truth = build(n, scenario == "heavy")
    res = {}
    for name, extra in (("SimHash K=12", ["--shortlist=12", "--stats"]), ("all pairs K=0", ["--shortlist=0", "--stats"])):
        got, secs, out = run("out", extra)
        lev = re.search(r"Levenshtein computations: (\d+)", out)
        s3 = re.search(r"3 global matching \(SimHash shortlist\) ([\d.]+) ms", out)
        ok = sum(got[i] == truth[i] for i in truth)
        res[name] = got
        print(f"{scenario:5s} n={n:6d}  {name:13s} accuracy {100*ok/n:5.1f}%  step3 {float(s3.group(1))/1000:6.2f}s  "
              f"Levenshtein {int(lev.group(1)):>11,}  total {secs:5.1f}s")
    a, b = res["SimHash K=12"], res["all pairs K=0"]
    same = sum(a[i] == b[i] for i in a)
    print(f"{'':5s} {'':7s}  SimHash agrees with all-pairs on {100*same/n:.2f}% of lines")
    if P2 and n == 20000 and scenario == "light":
        for heap in ("-Xmx1g", "-Xmx512m", "-Xmx64m", "-Xmx48m"):
            for name, cp in (("prototype2", P2), ("prototype3", "out")):
                got, secs, out = run(cp, [] if name == "prototype2" else ["--stats"], heap)
                print(f"      memory test {heap}: {name}: " + ("OK in %.1fs" % secs if got else "FAILED (%s)" % out))
