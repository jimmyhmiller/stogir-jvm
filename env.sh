# Where things are. JAVA_HOME is a JDK 21 with JVMCI (OpenJDK's has it).
export JAVA_HOME="${JAVA_HOME:-$HOME/Library/Java/JavaVirtualMachines/openjdk-21.0.1/Contents/Home}"
here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
library=dylib; [[ $(uname) == Darwin ]] || library=so
# The options that make HotSpot use this compiler.
stogir_options=(-XX:+UnlockExperimentalVMOptions -XX:+EnableJVMCI -XX:+UseJVMCICompiler -Djvmci.Compiler=stogir
    --add-modules jdk.internal.vm.ci -Dstogir.library="$here/build/libstogir-jvm.$library")
for p in services runtime meta hotspot code code.site common aarch64 hotspot.aarch64 amd64 hotspot.amd64; do stogir_options+=(--add-exports "jdk.internal.vm.ci/jdk.vm.ci.$p=ALL-UNNAMED"); done
stogir_options+=(--add-opens "jdk.internal.vm.ci/jdk.vm.ci.hotspot=ALL-UNNAMED")    # for where a method is
stogir_classes="$here/build/classes"
