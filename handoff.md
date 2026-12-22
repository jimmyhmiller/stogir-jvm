# Handoff: Stogir as HotSpot's JIT, 21 December 2026

Goal: reusable JIT support in Stogir, all in Coil (maps, deopt, OSR, tiers, usable by a JS
JIT too), plugged into a stock JVM through JVMCI, with times competitive with C2, and with
C1 at the low tier.

- **Backend:** `~/Documents/Code/projects/coil-stogir-declarative/.worktrees/jit-support`,
  branch `jit-support`. Reusable pieces are in `jit/` (see its README) and
  `native/cir-maps.pass`. Local commits only.
- **This project:** `java/stogir/Glue.java` is the JVMCI side, `src/*.coil` the compiler.
  `Coil.toml` points at the worktree above by path.

```sh
./build.sh                          # both halves
./test.sh                           # 7 programs, 3 collectors each, against the stock JVM
COMPILE_ALL=1 ./test.sh Objects Locks Handles Known
python3 -I tools/hot.py -w 7 -s 5 -n 10 CLASSPATH CLASS ARGS    # hottest instructions
```

`env.sh` needs bash (it finds itself by BASH_SOURCE). `-Dstogir.dump=DIR` writes each
method's code.

## What works

Fields, arrays, calls, inlining from profiles, allocation, locks, OSR, deoptimization,
G1/Serial/Parallel, method handles and lambdas (`src/handles.coil`: a call by a handle that
is known is of the method it goes to), and the intrinsics in `src/intrinsics.coil`. With
`-Xcomp` no method in the tests or in Json, CD and DeltaBlue is given up on.

## Times

AWFY, µs an iteration once warm (the median of three runs), `-XX:-TieredCompilation`, on a machine
others were using:

| program | C2 | C1 | Stogir | /C2 | /C1 |
|---|---|---|---|---|---|
| Bounce | 10300 | 31312 | 17361 | 1.69 | 0.55 |
| CD | 10645 | 19494 | 19524 | 1.83 | 1.00 |
| DeltaBlue | 13735 | 40272 | 23544 | 1.71 | 0.58 |
| Havlak | 28823 | 220406 | 49188 | 1.71 | 0.22 |
| Json | 51900 | 90515 | 71399 | 1.38 | 0.79 |
| List | 20429 | 27678 | 28808 | 1.41 | 1.04 |
| Mandelbrot | 40543 | 38239 | 36212 | 0.89 | 0.95 |
| NBody | 13582 | 13040 | 10845 | 0.80 | 0.83 |
| Permute | 22339 | 26186 | 23636 | 1.06 | 0.90 |
| Queens | 11288 | 26832 | 15872 | 1.41 | 0.59 |
| Richards | 73440 | 93387 | 77590 | 1.06 | 0.83 |
| Sieve | 30605 | 32443 | 29659 | 0.97 | 0.91 |
| Storage | 87927 | 166633 | 69850 | 0.79 | 0.42 |
| Towers | 19027 | 33812 | 22727 | 1.19 | 0.67 |

CD needs about 25 iterations to settle: judge it by warm iterations, not by the best of 15.

## Learned from bugs

- HotSpot saves only the low halves of the vector registers where it stops a thread, unless
  the reference map says registers are of 16 bytes. Sieve gave wrong answers until it did.
  `lengthy` in `tests/Rounds.java` tests it; `-XX:+UnlockDiagnosticVMOptions
  -XX:GuaranteedSafepointInterval=1` stops threads all the time.
- Calls in C keep only the low halves of v8 to v15: `halves-test` in the backend's
  `tests/maps.coil`.
- HotSpot finds what a call is of by the bytecode, so a method handle's target that is not
  inlined has to be called as the bytecode does (`calls/itself`).

## Next

1. List, Queens, Bounce, DeltaBlue, CD and Havlak against C2: escape analysis, branches never
   taken, compiled exception handlers, more intrinsics. A `csel` is made in hot code though
   only cold exits read it; references going round a loop still choose between 0 and widened.
2. DeltaBlue's speed varies from run to run; it is not known why.
3. The quick tier against C1, then a report against C2 and C1.
4. Small things: G1 barriers for fresh objects, memset calls for small arrays.

Take general-optimizations' gemver/atax fix (`unsigned-of` in `backend/ranges.pass`) once it is
committed. `backend-tie-on-node-kind` (ties broken on node numbers) is in the
`coil-stogir-declarative` pad; nobody has started on it.
