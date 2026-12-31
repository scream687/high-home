"""python3 show.py questions java rust: says how many answers differ, with a few examples."""
import sys
from collections import Counter
q, j, r = (open(f).read().split('\n')[:-1] for f in sys.argv[1:])
q = [l for l in q for _ in range(3 if l.split('\t')[0] in ('num', 'sky', 'weather') else 1)]
assert len(q) == len(j) == len(r), (len(q), len(j), len(r))
letters = 0
seen, wrong, meant = Counter(), Counter(), Counter()
for l, a, b in zip(q, j, r):
    k = l.split('\t')[0]; seen[k] += 1
    if k == 'say': meant[a.split('|')[0].split(':')[0]] += 1
    if k == 'char':  # Only letters that both know: each language comes with its own year's list.
        x, y = (dict(p.split('=', 1) for p in t.split(' ') if '=' in p) for t in (a, b))
        letters += len(x.keys() & y.keys()); a, b = (' '.join(c + '=' + t[c] for c in sorted(x.keys() & y.keys())) for t in (x, y))
    if a == b: continue
    wrong[k] += 1
    if wrong[k] > 4: continue
    if k == 'char': print(l, [(x, y) for x, y in zip(a.split(' '), b.split(' ')) if x != y][:4])
    else: print(l[:200], '\n  Java', a[:300], '\n  Rust', b[:300])
print('Asked', dict(seen), 'letters', letters); print('Different', dict(wrong)); print('Java understood', dict(meant))
sys.exit(1 if wrong else 0)
