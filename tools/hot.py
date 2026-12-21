#!/usr/bin/env python3
"""Where a Java program spends its time in the code this compiler made.

    hot.py [-s SECONDS] [-n METHODS] [-w WARMUP] CLASSPATH CLASS [ARGS...]

Runs it, samples it (macOS `sample`), and prints the methods with the most samples, each
with its hottest instructions and what is around them. The program has to run for longer
than the warmup and the samples take."""
import argparse, collections, os, re, subprocess, sys, tempfile, time

ap = argparse.ArgumentParser()
ap.add_argument('-s', type=int, default=4)
ap.add_argument('-n', type=int, default=3)
ap.add_argument('-w', type=int, default=6)
ap.add_argument('-c', type=int, default=6, help='instructions shown around a hot one')
ap.add_argument('rest', nargs=argparse.REMAINDER)
a = ap.parse_args()
root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
env = subprocess.run(['bash', '-c', f'cd {root}; source ./env.sh; echo "$JAVA_HOME"; echo "$stogir_classes"; printf "%s\\n" "${{stogir_options[@]}}"'],
                     capture_output=True, text=True, check=True).stdout.splitlines()
home, classes, options = env[0], env[1], env[2:]
work = tempfile.mkdtemp(prefix='hot.')
p = subprocess.Popen([f'{home}/bin/java', '-Xmx2g', *options, f'-Dstogir.dump={work}', '-XX:-TieredCompilation', '-cp',
                      f'{classes}:{a.rest[0]}', *a.rest[1:]], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, cwd=root)
time.sleep(a.w)
subprocess.run(['sample', str(p.pid), str(a.s), '1', '-file', f'{work}/sample.txt'], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
if p.poll() is not None: sys.exit('the program ended before it was sampled')
p.kill()

placed = [(int(x), int(n), name) for x, n, name in (l.split(' ', 2) for l in open(f'{work}/placed.txt').read().splitlines())]
# How often each address was where a thread was: a line of the call tree less what is below it.
at, other = collections.Counter(), collections.Counter()
rows = []
for l in open(f'{work}/sample.txt'):
    if l.startswith('Total number'): break
    m = re.match(r'^([ +!:|]*)(\d+) (.*?)\s+(?:\(in (.*?)\).*?)?\[(0x[0-9a-f]+(?:,0x[0-9a-f]+)*)', l)
    if m: rows.append((len(m[1]), int(m[2]), m[3], m[4], [int(x, 16) for x in m[5].split(',')]))
for i, (deep, n, name, lib, where) in enumerate(rows):
    below = 0
    for d, k, *_ in rows[i + 1:]:
        if d <= deep: break
        if d == deep + 2: below += k
    own = n - below
    if own <= 0: continue
    if name.startswith('???'): at[where[0]] += own
    elif not re.search('wait|mach_msg|semaphore|kevent|workq|start|bsdthread', name): other[f'{name} ({lib})'] += own
by = collections.defaultdict(collections.Counter)
for x, n in at.items():
    home_of = [q for q in placed if q[0] <= x < q[0] + q[1]]
    if home_of: by[home_of[-1]][x - home_of[-1][0]] += n
    else: other['the VM\'s own stubs, or the interpreter'] += n
total = sum(at.values()) + sum(other.values())
print(f'{total} samples')
for q, c in sorted(by.items(), key=lambda t: -sum(t[1].values()))[:12]: print(f'{sum(c.values()) * 100 / total:5.1f}%  {q[2]}  ({q[1]} bytes)')
for name, n in other.most_common(8): print(f'{n * 100 / total:5.1f}%  {name}')

def listing(name):
    b = open(f'{work}/{name}.bin', 'rb').read()
    b = b[:len(b) // 4 * 4]
    with open(f'{work}/a.s', 'w') as o: o.write('.text\n' + ''.join('.inst 0x%08x\n' % int.from_bytes(b[i:i + 4], 'little') for i in range(0, len(b), 4)))
    subprocess.run(['clang', '-c', '-target', 'arm64-apple-macos', f'{work}/a.s', '-o', f'{work}/a.o'], check=True)
    out = subprocess.run(['objdump', '-d', '--no-show-raw-insn', f'{work}/a.o'], capture_output=True, text=True).stdout
    return {int(m[1], 16): m[2] for m in re.finditer(r'^\s*([0-9a-f]+):\s*(.*)$', out, re.M)}
for q, c in sorted(by.items(), key=lambda t: -sum(t[1].values()))[:a.n]:
    print(f'\n== {q[2]}')
    code, own = listing(q[2]), sum(c.values())
    shown = set()
    for x, n in c.most_common(40):
        if n * 100 < own: break
        shown.update(range(x - 4 * a.c, x + 4 * a.c + 4, 4))
    last = None
    for x in sorted(shown):
        if x not in code: continue
        if last is not None and x != last + 4: print('        ...')
        print(f'{c[x] * 100 / own:5.1f}%' if c[x] else '      ', f'{x:5x}  {code[x]}')
        last = x
