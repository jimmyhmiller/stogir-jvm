# Handoff: Stogir as HotSpot's JIT, 22 December 2026

Goal: reusable JIT support in Stogir, all in Coil (maps, deopt, OSR, tiers, usable by a JS
JIT too), plugged into a stock JVM (JDK 21.0.1) through JVMCI, with times competitive with
C2, and with C1 at the low tier. On AArch64 (this Mac) and x86-64 (the Linux host).

- **Backend:** `~/Documents/Code/projects/coil-stogir-declarative/.worktrees/jit-support`,
  branch `jit-support`. Reusable pieces are in `jit/` (see its README), `native/cir-maps.pass`
  and `native/cir-rounds.pass`. Local commits only.
- **This project:** `java/stogir/Glue.java` is the JVMCI side, `src/*.coil` the compiler
  (`src/a64.coil` and `src/x64.coil` are what differs by machine). `Coil.toml` points at the
  worktree above by path. Local commits only.

```sh
./build.sh                          # both halves
./test.sh                           # 18 programs, 3 collectors each, against the stock JVM
COMPILE_ALL=1 ./test.sh Objects Known Strings Throws Rounds Handles Arrays Atomics Monitors
python3 -I tools/hot.py -w 7 -s 5 -n 10 CLASSPATH CLASS ARGS    # hottest instructions
```

`env.sh` needs bash. `-Dstogir.dump=DIR` writes each method's code, `STOGIR_JVM_CIR=1` prints
its CIR before and after the backend's loop pass. `bench/Common.java` has 67 kernels of
everyday Java: strings, collections, streams, exceptions, locks, numbers.

**The checked build.** `coil build src/glue.coil --shared --release --debug-checks -o LIB`,
run with `-Dstogir.library=LIB`, stops at the first list index out of range. Release builds
check nothing, so such a bug is silent until it hits an unmapped page (it took Renaissance's
movie-lens down once). Run the tests and the kernels with it after any large change.

## What works

Fields, arrays, calls, inlining from profiles, allocation, objects that need not be made,
locks (inflated ones in place, too), exceptions, OSR, deoptimization, G1/Serial/Parallel,
method handles and lambdas, and the intrinsics in `src/intrinsics.coil`. The 25 Renaissance
programs tried all run. AWFY passes under `-Xcomp`, a small heap, heap verification and constant
safepoints; Rhino under the last three and the serial collector.

## Times

Times over the other compiler's, warm: under 1 is faster than it. 22 December 2026.

**AWFY, Mac** (medians of 3 runs)

| | /C2 | /C1 |
|---|---|---|
| Bounce | 1.06 | 0.35 |
| CD | 0.96 | 0.52 |
| DeltaBlue | 0.78 | 0.26 |
| Havlak | 1.16 | 0.16 |
| Json | 0.79 | 0.44 |
| List | 1.02 | 0.75 |
| Mandelbrot | 1.02 | 0.95 |
| NBody | 0.78 | 0.81 |
| Permute | 1.03 | 0.85 |
| Queens | 1.04 | 0.44 |
| Richards | 0.99 | 0.77 |
| Sieve | 1.00 | 0.94 |
| Storage | 0.72 | 0.39 |
| Towers | 1.16 | 0.66 |

**Rhino 1.7.15 as an interpreter (`setOptimizationLevel(-1)`), Mac** (best of 5 rounds, over C2; Spool's
nine scripts in `~/Documents/Code/projects/spool/bench/rhino/js`)

| | /C2 |
|---|---|
| Fibonacci | 0.64 |
| Mandelbrot | 0.70 |
| Trees | 0.77 |
| Numeric | 0.80 |
| Closures | 0.84 |
| Words | 0.90 |
| Sieve | 0.95 |
| Orders | 0.99 |
| Hello | 1.13 |

Geometric mean 0.85. What did it: ways of a `switch` never gone are left out (`compile.coil`, `went-to`),
cheap values are made where they are read when few cases read them (`schedule.pass`, `for-few?`), a switch
of 12 cases or more goes by a table though its keys are far apart (`cfg.pass`, `by-table?`), and the steps of
a constant are no use of it (`alloc.pass`, `drop-unwanted`). `tests/Switches.java` tests the first.
Not done: a box where one way brings an object and the other a new `Double` is still made there.

**Rhino 1.9.3 running Octane, Linux x86-64** (ms, medians of 3 runs)

| | C2 | Stogir | /C2 |
|---|---|---|---|
| richards | 13.8 | 16.0 | 1.16 |
| deltablue | 12.8 | 14.8 | 1.16 |
| crypto | 30.4 | 33.1 | 1.09 |
| raytrace | 23.8 | 26.4 | 1.11 |
| earley-boyer | 45.0 | 47.7 | 1.06 |
| regexp | 167.6 | 179.1 | 1.07 |
| splay | 34.7 | 30.3 | 0.87 |
| navier-stokes | 25.6 | 27.0 | 1.05 |

**Renaissance, Linux x86-64** (ms, one run each, median of the last third of 20 rounds, two
programs at a time, both compilers on the same half of the chip: cores 0-7 and 8-15 have a
cache each, and a run on cores of both took up to 30% longer)

| | C2 | Stogir | /C2 |
|---|---|---|---|
| scrabble | 75 | 79 | 1.05 |
| page-rank | 2478 | 2816 | 1.14 |
| future-genetic | 699 | 693 | 0.99 |
| akka-uct | 5156 | 5897 | 1.14 |
| movie-lens | 4967 | 6096 | 1.23 |
| scala-doku | 1865 | 1610 | 0.86 |
| chi-square | 348 | 304 | 0.87 |
| fj-kmeans | 1026 | 1473 | 1.44 |
| rx-scrabble | 62 | 62 | 1.01 |
| db-shootout | 3121 | 3570 | 1.14 |
| neo4j-analytics | 801 | 1026 | 1.28 |
| finagle-http | 1125 | 1307 | 1.16 |
| reactors | 5155 | 5470 | 1.06 |
| dec-tree | 469 | 577 | 1.23 |
| scala-stm-bench7 | 599 | 655 | 1.09 |
| naive-bayes | 516 | 563 | 1.09 |
| als | 1699 | 1799 | 1.06 |
| par-mnemonics | 1150 | 1235 | 1.07 |
| scala-kmeans | 91 | 145 | 1.59 |
| philosophers | 1189 | 1656 | 1.39 |
| log-regression | 625 | 896 | 1.43 |
| gauss-mix | 4087 | 6485 | 1.59 |
| mnemonics | 1455 | 1493 | 1.03 |
| dotty | 598 | 1059 | 1.77 |
| finagle-chirper | 1441 | 1712 | 1.19 |

**Everyday Java, Mac** (`bench/Common.java`, one run each): 31 of 67 faster than C2. Farthest behind:
string-chars 3.11, utf8 1.81, string-search 1.81, matrix 1.78, bytebuffer 1.70, sort-ints 1.62, string-replace 1.59, string-wide 1.49, reflection 1.46, hashmap-get 1.44, fib 1.32, string-compare 1.26.
`string-chars` depends on what ran before it: 17 ms alone, 33 ms after other kernels.

Give both compilers `-XX:ReservedCodeCacheSize=240m`, as an ordinary JVM has: with
`-XX:-TieredCompilation` HotSpot makes it 48 MB, and throws code away once that is full.

## Learned from bugs

- HotSpot saves only the low halves of the vector registers where it stops a thread, unless
  the reference map says registers are of 16 bytes. Sieve gave wrong answers until it did.
  `lengthy` in `tests/Rounds.java` tests it; `-XX:+UnlockDiagnosticVMOptions
  -XX:GuaranteedSafepointInterval=1` stops threads all the time.
- Calls in C keep only the low halves of v8 to v15: `halves-test` in the backend's
  `tests/maps.coil`.
- HotSpot finds what a call is of by the bytecode, so a method handle's target that is not
  inlined has to be called as the bytecode does (`calls/itself`).
- `coil build -O2` without `--release` takes Coil's quick backend: this compiler was built
  unoptimized, and compiled half as fast, until that was noticed.
- The backend's checks are judged by their exit code, not by a pipeline's: `python3 -u
  tools/check.py "$(which coil)" > FILE 2>&1; echo $?` (it wants the compiler as an argument).


## Next

1. **Code size.** Ours is 2.5 to 3 times C2's, which probably hurts large programs: calls of the runtime by a 10-byte address, slow ways of allocation, cold exits.
2. **Values wanted only on cold ways** are stored to the frame in every round of a hot loop
   (`backend/alloc.pass`: `find-late`, `delay-stores`). That also keeps an `if` from
   becoming a choice.
3. **Loops are never split by a test that is the same every round** (is this string Latin-1?).
   C2 makes one loop for each answer. And they are not unrolled as C2 does (`matrix`,
   `bytebuffer`).
4. Exceptions the hardware finds (null, bounds) thrown again and again go back to the
   interpreter each time; C2 throws them in place.
5. The quick tier against C1; warm-up, which nobody has worked on.
6. Small: G1 barriers for fresh objects, `Unsafe.copyMemory0` and `Reference.clear0` called
   natively.

Take general-optimizations' gemver/atax fix (`unsigned-of` in `backend/ranges.pass`) once it is
committed. `backend-tie-on-node-kind` (ties broken on node numbers) is in the
`coil-stogir-declarative` pad; nobody has started on it.
