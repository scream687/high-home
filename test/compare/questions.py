"""Makes the questions: python3 questions.py <weather folder> > questions.tsv. The same ones every time."""
import glob, random, re, sys, os
random.seed(7); R = random.random; here = os.path.dirname(os.path.abspath(__file__)) + '/../..'
src = open(here + '/rust/src/tables.rs').read(); test = open(here + '/rust/tests/orders.rs').read()
sentences = [s for s in re.findall(r'"([^"\n]+)"', test)] + re.findall(r'"([^"<\n|]+)"', src)
words = sorted({w for s in re.findall(r'"([^"\n]*)"', src) for w in re.split(r'[|()?:!^$\[\]+<>]', s) if w.strip()} | {w for s in sentences for w in s.split()})
q = lambda *a: print('\t'.join(map(str, a)))
for s in dict.fromkeys(sentences): q('say', s); q('say', s.upper() + '!'); q('say', 'अरे ' + s + ' please')
for w in words: q('say', w); q('app', w)
for i in range(60000): q('say', ' '.join(random.choice(words) for _ in range(random.randint(1, 7))))
for i in range(20000):  # A real sentence with one word changed, dropped or added.
    s = random.choice(sentences).split(); k = random.randrange(len(s)); s[k:k + random.randint(0, 1)] = random.sample(words, random.randint(0, 2)); q('say', ' '.join(s))
for i in range(20000): q('app', ''.join(random.choice('aeiouhycckpqtionrlwxz sbdfgjmnvआकचछटतपबमयरलवसहािीुेैोौ्ं') for _ in range(random.randint(1, 14))))
for c in range(0, 0x20000, 256): q('char', c)
for i in range(20000): q('num', random.choice([round(random.uniform(-200, 200), random.randint(0, 4)), round(random.uniform(-5e7, 5e7), 2), random.randint(-9999, 99999999) / 2]))
for i in range(20000): a = random.randint(17 * 10**11, 19 * 10**11); q('time', a, a + random.choice([0, random.randint(-10**9, 10**9), random.randint(-10**6, 10**6)]), round(random.uniform(-85, 85), 2), round(random.uniform(-180, 180), 2))
codes = [0, 1, 2, 3, 45, 48, 51, 55, 56, 57, 61, 65, 66, 67, 71, 75, 77, 80, 82, 85, 86, 95, 96, 99]
for i in range(20000): q('sky', round(random.uniform(-15, 48), 1), random.choice(codes), random.choice(['NaN', 199, 200, 499.9, 500, round(random.uniform(0, 900)), 20000]), round(random.uniform(0, 70), 1), i % 2, ','.join(str(random.choice([0, 0, 0, .1, .2, 1.9, 3])) for _ in range(random.randint(1, 8))), ','.join(str(random.choice(codes)) for _ in range(random.randint(1, 8))))
for i in range(5000): q('aqi', *[','.join('NaN' if R() < .25 else str(round(random.uniform(-2, 500), 1)) for _ in range(24)) for _ in '12'])
for i in range(5000): q('grid', random.randint(200, 4000), random.randint(200, 4000))
for i in range(500): q('drive', ','.join(str(random.choice([-1, 0, 0, 2, 5, 9, 30, 60, 90])) for _ in range(random.randint(1, 60))))
for f in sorted(glob.glob(sys.argv[1] + '/*.json')): q('weather', f)
