#!/bin/bash
# The tests in tests/, each of which prints what it worked out: with this compiler, under
# each collector, it must print what the stock JVM does. build.sh first.
#   test.sh [NAME ...]
# COMPILE_ALL=1 compiles every method before it first runs (-Xcomp), the JDK's own too.
set -uo pipefail
cd "$(dirname "$0")"
source ./env.sh
mkdir -p build/tests
asm=(--add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED)   # what Below writes a class with
quiet=-XX:-UsePerfData                                     # a file of it may be taken, which HotSpot tells of
[[ -n ${BUILT:-} ]] ||
"$JAVA_HOME/bin/javac" "${asm[@]}" -d build/tests tests/*.java || exit 1
arguments() {
    case $1 in
        Arrays) echo 1500;;
        Rounds) echo 4000;;
        Objects) echo 60000;;
        Locks) echo 60000;;
        Handles) echo 40000;;
        Known) echo 40000;;
        Ways) echo 60000;;
        Spared) echo 40000;;
        Boxes) echo 30000;;
        Monitors) echo 40000;;
        Atomics) echo 200000;;
        Switches) echo 40000;;
    esac
}
names=("$@")
[[ ${#names[@]} -gt 0 ]] || names=(Arrays Kernels Rounds Objects Locks Handles Known Below Refers Sites Ways Spared Boxes Throws Strings Monitors Atomics Switches)
extra=(-Xmx64m); [[ -n ${COMPILE_ALL:-} ]] && extra=(-Xmx256m -Xcomp)
bad=0
for name in "${names[@]}"; do
    out=$(mktemp -d)
    "$JAVA_HOME/bin/java" $quiet "${asm[@]}" -cp build/tests "$name" $(arguments "$name") >"$out/stock" 2>&1 &
    for gc in G1 Serial Parallel; do
        "$JAVA_HOME/bin/java" $quiet "${asm[@]}" "${stogir_options[@]}" "-XX:+Use${gc}GC" "${extra[@]}" -XX:-TieredCompilation \
            -cp "$stogir_classes:build/tests" "$name" $(arguments "$name") >"$out/$gc" 2>&1 &
    done
    wait
    for gc in G1 Serial Parallel; do
        if diff "$out/stock" "$out/$gc" >"$out/diff"; then echo "ok   $name $gc"
        else echo "FAIL $name $gc"; head -20 "$out/diff"; bad=1; fi
    done
done
exit $bad
