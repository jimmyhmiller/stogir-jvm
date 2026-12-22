#!/bin/bash
# The tests in tests/, each of which prints what it worked out: with this compiler, under
# each collector, it must print what the stock JVM does. build.sh first.
#   test.sh [NAME ...]
# COMPILE_ALL=1 compiles every method before it first runs (-Xcomp), the JDK's own too.
set -uo pipefail
cd "$(dirname "$0")"
source ./env.sh
mkdir -p build/tests
[[ -n ${BUILT:-} ]] ||
"$JAVA_HOME/bin/javac" -d build/tests tests/*.java || exit 1
arguments() {
    case $1 in
        Arrays) echo 1500;;
        Rounds) echo 4000;;
        Objects) echo 60000;;
        Locks) echo 60000;;
        Handles) echo 40000;;
        Known) echo 40000;;
    esac
}
names=("$@")
[[ ${#names[@]} -gt 0 ]] || names=(Arrays Kernels Rounds Objects Locks Handles Known)
extra=(-Xmx64m); [[ -n ${COMPILE_ALL:-} ]] && extra=(-Xmx256m -Xcomp)
bad=0
for name in "${names[@]}"; do
    out=$(mktemp -d)
    "$JAVA_HOME/bin/java" -cp build/tests "$name" $(arguments "$name") >"$out/stock" 2>&1 &
    for gc in G1 Serial Parallel; do
        "$JAVA_HOME/bin/java" "${stogir_options[@]}" "-XX:+Use${gc}GC" "${extra[@]}" -XX:-TieredCompilation \
            -cp "$stogir_classes:build/tests" "$name" $(arguments "$name") >"$out/$gc" 2>&1 &
    done
    wait
    for gc in G1 Serial Parallel; do
        if diff "$out/stock" "$out/$gc" >"$out/diff"; then echo "ok   $name $gc"
        else echo "FAIL $name $gc"; head -20 "$out/diff"; bad=1; fi
    done
done
exit $bad
