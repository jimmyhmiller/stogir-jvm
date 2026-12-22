#!/bin/bash
# The Java glue (java/) and the compiler (src/), into build/.
#   build.sh            both
#   build.sh java       the glue only
set -euo pipefail
cd "$(dirname "$0")"
source ./env.sh
mkdir -p build/classes
if [[ ${1:-all} != coil ]]; then
    exports=()
    for p in services runtime meta hotspot code code.site common aarch64 hotspot.aarch64 amd64 hotspot.amd64; do exports+=(--add-exports "jdk.internal.vm.ci/jdk.vm.ci.$p=ALL-UNNAMED"); done
    "$JAVA_HOME/bin/javac" -d build/classes "${exports[@]}" --add-modules jdk.internal.vm.ci -Xlint:-options java/stogir/*.java
    mkdir -p build/classes/META-INF/services
    cp META-INF/services/* build/classes/META-INF/services/
fi
if [[ ${1:-all} != java ]]; then
    # Optimized: with -O2 alone coil takes its quick backend, and this compiles half as fast.
    coil build src/glue.coil --shared --release -o "build/libstogir-jvm.$library"
fi
