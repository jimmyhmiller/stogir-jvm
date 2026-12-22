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
./test.sh                           # 17 programs, 3 collectors each, against the stock JVM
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
method handles and lambdas, and the intrinsics in `src/intrinsics.coil`. All of Renaissance
that was tried runs, with and without `-Xcomp` stress on AWFY and Rhino.

@@TIMES@@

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

1. **Code size.** Ours is 2.5 to 3 times C2's, which hurts large programs (dotty is the
   worst): calls of the runtime by a 10-byte address, slow ways of allocation, cold exits.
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
