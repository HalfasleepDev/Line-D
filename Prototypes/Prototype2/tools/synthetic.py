# Synthetic large-file test.
# Builds an "old" file by repeating real Java lines, applies ~5% random edits 
# (modify, delete, insert) while tracking where every line came from 
# Then scores each prototype's XML against that exact ground truth.
# Every prototype sees identical inputs.
#
#   python3 tools/synthetic.py                                   # prototype 2 only (needs out/)
#   python3 tools/synthetic.py prototype1=../Prototype1/out prototype2=out
#   python3 tools/synthetic.py --corpus ../Prototype1/src/main/java prototype2=out
#
# Default corpus: ../Prototype1/src/main/java if present (plain code), else src/main/java.

import glob, os, random, re, subprocess, sys, time, xml.etree.ElementTree as ET

# AI assist
args = sys.argv[1:]
corpus = "../Prototype1/src/main/java" if os.path.isdir("../Prototype1/src/main/java") else "src/main/java"
if args[:1] == ["--corpus"]:
    corpus, args = args[1], args[2:]
runs = [a.split("=", 1) for a in args] or [["prototype2", "out"]]

src = []
for f in sorted(glob.glob(os.path.join(corpus, "*.java"))):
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

print(f"corpus: {corpus} ({len(src)} lines)")
random.seed(7)
for n in (1000, 5000, 20000):
    old = (src * (n // len(src) + 1))[:n]
    new = [(i, l) for i, l in enumerate(old, 1)]          # (origin old line or -1, text)
    for _ in range(n // 20):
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
    open("/tmp/s_old.java", "w").write("\n".join(old) + "\n")
    open("/tmp/s_new.java", "w").write("\n".join(l for _, l in new) + "\n")
    changed = [i for i in truth if truth[i] == -1 or old[i - 1] != new[truth[i] - 1][1]]
    for name, cp in runs:
        t0 = time.time()
        p = subprocess.run(["java", "-Xmx3g", "-cp", cp, "Main", "/tmp/s_old.java", "/tmp/s_new.java", "/tmp/s.xml"],
                           stdout=subprocess.DEVNULL, stderr=subprocess.PIPE, text=True)
        secs = time.time() - t0
        if p.returncode != 0:
            print(f"n={n:6d}  {name:11s} FAILED: {p.stderr.strip().splitlines()[0] if p.stderr else p.returncode}")
            continue
        got = {int(e.get('old')): int(e.get('new')) for e in ET.parse('/tmp/s.xml').getroot().iter('line')}
        ok = sum(got[i] == truth[i] for i in truth)
        wrong = sum(got[i] != truth[i] and got[i] > 0 and truth[i] > 0 for i in truth)
        missed = sum(got[i] == -1 and truth[i] > 0 for i in truth)
        false = sum(got[i] > 0 and truth[i] == -1 for i in truth)
        okc = sum(got[i] == truth[i] for i in changed)
        print(f"n={n:6d}  {name:11s} accuracy {100*ok/n:5.1f}%  changed-only {okc}/{len(changed)} = "
              f"{100*okc/max(1,len(changed)):5.1f}%  wrong {wrong:3d}  missed {missed:3d}  false {false:3d}  "
              f"total run {secs:5.1f}s")
