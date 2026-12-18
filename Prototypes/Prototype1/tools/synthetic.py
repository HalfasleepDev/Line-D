# Synthetic large-file test: start from real Java lines, apply ~5% random edits while tracking where every line came from, then score Line-d's XML against that truth.

# AI assist
import random, glob, re, subprocess, sys, xml.etree.ElementTree as ET
random.seed(7)
src=[]
for f in sorted(glob.glob('src/main/java/*.java')): src+=open(f).read().splitlines()
def modify(s):
    r=random.random()
    if r<0.33: return s+" // edited"
    if r<0.66:
        ids=re.findall(r'\b[a-z][A-Za-z0-9]{2,}\b', s)
        if ids: w=random.choice(ids); return s.replace(w, w+"New", 1)
    return s.replace(";", ", 1);", 1) if ";" in s else s+" x"
for n in (1000, 5000, 20000):
    old=(src*(n//len(src)+1))[:n]
    new=[(i,l) for i,l in enumerate(old,1)]     # (origin old line or -1, text)
    for _ in range(n//20):
        k=random.randrange(len(new)); op=random.random()
        if op<0.33 and new[k][1].strip():
            new[k]=(new[k][0], modify(new[k][1]))
        elif op<0.66: del new[k]
        else: new.insert(k,(-1,"        int added%d = compute(%d);"%(k,k)))
    truth={i:-1 for i in range(1,n+1)}
    for j,(o,_) in enumerate(new,1):
        if o>0: truth[o]=j
    open('/tmp/s_old.java','w').write("\n".join(old)+"\n")
    open('/tmp/s_new.java','w').write("\n".join(l for _,l in new)+"\n")
    subprocess.run(["java","-Xmx3g","-cp","out","Main","/tmp/s_old.java","/tmp/s_new.java","/tmp/s.xml"],
                   stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, check=True)
    got={int(e.get('old')):int(e.get('new')) for e in ET.parse('/tmp/s.xml').getroot().iter('line')}
    ok=sum(got[i]==truth[i] for i in truth)
    wrong=sum(got[i]!=truth[i] and got[i]>0 and truth[i]>0 for i in truth)
    missed=sum(got[i]==-1 and truth[i]>0 for i in truth)
    false=sum(got[i]>0 and truth[i]==-1 for i in truth)
    changed=[i for i in truth if truth[i]==-1 or old[i-1]!=new[truth[i]-1][1]]
    okc=sum(got[i]==truth[i] for i in changed)
    print(f"n={n:6d}  accuracy {100*ok/n:5.1f}%  wrong {wrong}  missed {missed}  false {false}  "
          f"| on changed lines only: {okc}/{len(changed)} = {100*okc/max(1,len(changed)):.1f}%")
