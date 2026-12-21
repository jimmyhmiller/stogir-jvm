# Handoff: Stogir as HotSpot's JIT, 21 December 2026

Goal (the user's words, paraphrased): build reusable JIT support in Stogir, all in Coil
(maps, deopt, OSR, tiers, usable by a JS JIT too). Plug it into a real JVM through JVMCI,
and get times competitive with C2, and with C1 at the low tier.

Two repositories:

- **Backend:** `~/Documents/Code/projects/coil-stogir-declarative/.worktrees/jit-support`,
  branch `jit-support`. Reusable pieces live in `jit/` and `native/cir-maps.pass`
  (see `jit/README.md`). Local commits only.
- **This project (`stogir-jvm`):** the JVMCI compiler. `java/stogir/Glue.java` is the
  JVMCI side. `src/*.coil` hold the bytecode-to-CIR compiler and the glue. `Coil.toml`
  points at the worktree above by path.

Build and run:

```sh
./build.sh java                                   # Glue.java -> build/classes
coil build src/glue.coil --shared -O2 -o build/libstogir-jvm.dylib
source env.sh
$JAVA_HOME/bin/java "${stogir_options[@]}" -XX:-TieredCompilation -cp $stogir_classes:build/tests Arrays 3000
```

Debugging switches:

- `-Dstogir.dump=DIR` writes each method's code as `.bin`.
- `STOGIR_JVM_CIR=1` prints each method's CIR before it is finished.

## What works

- Stock HotSpot JDK 21.0.1 (macOS, AArch64) runs Stogir-compiled methods.
- **Supported bytecode:**
  - int, long, float and double arithmetic and compares;
  - locals and branches, including switches;
  - null, references and reference compares;
  - arrays: loads, stores and `arraylength`, with compressed oops and a non-zero base.
- **Checks:** null, bounds and divide-by-zero checks deoptimize through HotSpot's
  uncommon-trap blob, and the interpreter throws the exception.
- **Safepoints and GC:**
  - Safepoint polls carry reference maps.
  - References can stay in registers across a poll: the maps report "register, and
    also this frame slot", and after the poll the value is read again (AGAIN).
- **Correctness:** `tests/Arrays.java` with 3000 rounds of GC stress gives the stock
  JVM's output under G1, Serial and Parallel. It also passes with VerifyBeforeGC and
  VerifyAfterGC.
- **Loop polls:** an innermost loop polls once every 1000 rounds (`jit/rounds.coil`,
  `jit/loops.coil`) instead of on every round.

## Times (`tests/Loops.java`, µs, best of two, quiet machine, `-XX:-TieredCompilation`)

| kernel | C2 | Stogir |
|---|---|---|
| sieve | 12616 | 17653 |
| dot | 1287 | 3022 |
| matmul | 5735 | 7373 |
| hash | 9000 | 9537 |
| insertion | 3069 | 14354 |

Insertion was about 12300 before loop budgets. In its short inner loop the budget
counter costs more than skipping the poll saves. Look at that first; budgeting only
loops that the backend finds counted is one option.

## Commits this session (jit-support)

- `dc8e788`: ranges fix. A loop counter wasn't guessed to count up after block
  arguments moved to edges (891a989), so no counted loop's bounds check was removed.
  It also relates checks on sign-extended words.
  - Timing was neutral overall.
  - It costs gemver and atax about 1.2x in instructions: a vectorized `i*j % n` stays
    scalar once proven non-negative. The general-optimizations session has the
    diagnosis and an uncommitted fix; see below.
- `3c1b116`: AGAIN, AF-CHANGED and map value 5. These keep references in registers
  over calls that see registers.
  - Suite PASS.
  - All 248 programs that flip.py builds make byte-identical code.
- `138e2d8`: `jit/loops.coil` and `jit/rounds.coil`. They have **no backend test of
  their own yet**, and only stogir-jvm exercises them. Write `tests/rounds.coil`.

## Bugs found, not fixed

- **Ties broken on node numbers.** Inserting a node in the middle of
  `backend/nodes.ir` renumbers the nodes after it. That changed the code of pifft
  and miniGMG (ldrsw vs ldr + add sxtw), so some choice breaks equal costs on node
  numbers. AGAIN was put last to avoid it. Find the pass; it makes results depend
  on file order. Also recorded in parity's handoff.md (next steps, item 7) and in
  the `coil-stogir-declarative` pad (cell `backend-tie-on-node-kind`). Nobody has
  started on it.
- **gemver/atax regression** from `dc8e788`. It is fixed, but not committed, in the
  general-optimizations worktree `.worktrees/parity`: `unsigned-of` in
  `backend/ranges.pass` keeps an unsigned remainder 32-bit when its range fits, so
  the vectorizer can do it. Its test is `small-remainders` in `tests/optimized.coil`.
  Take it onto jit-support once it is committed.
- **CIR can't return to a half-written block.** `set-block!` starts a new instruction
  range, so an unended block loses what it held. stogir-jvm now queues blocks
  (`Unwritten`, written at the end of each block). Ideally the CIR builder would
  refuse to return to a half-written block instead of failing later in SSA checks.

## Next steps, in order

1. **Hoist invariant checks out of loops.** In `dot` the inner loop no longer polls,
   but it still null-checks both arrays and reloads `b.length` every round. That
   needs loop predication or unswitching on loop-invariant conditions, and hoisting
   loads marked KEPT (`access` grant 4, which array lengths now carry). Then the
   bounds check on the second array, then vectorization.
2. Restore insertion sort (see above).
3. Don't save d8–d15 when HotSpot's convention doesn't need it. Remove the duplicate
   element load kept for trap state.
4. **P2: what real programs need.**
   - field access with card marks;
   - static, special and virtual calls (shims with a post-call nop and inline
     caches);
   - TLAB allocation;
   - an exception handler stub;
   - frem/drem and aastore.
5. **P3–P5.**
   - P3: OSR entry (`jit/tier.coil` has places).
   - P4: profiles, inlining and CHA.
   - P5: a quick tier, measured against C1.
6. Benchmarks (AWFY and others) against C2 and C1, in a report that shows only the
   latest build.

Pads were not updated this session. Add a `stogir-jvm` pad linked from
`coil-stogir-declarative` and `all-projects`.
