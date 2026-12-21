# Where things are. JAVA_HOME is a JDK 21 with JVMCI (OpenJDK's has it).
export JAVA_HOME="${JAVA_HOME:-$HOME/Library/Java/JavaVirtualMachines/openjdk-21.0.1/Contents/Home}"
here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# The options that make HotSpot use this compiler.
stogir_options=(-XX:+UnlockExperimentalVMOptions -XX:+EnableJVMCI -XX:+UseJVMCICompiler -Djvmci.Compiler=stogir
    --add-modules jdk.internal.vm.ci -Dstogir.library="$here/build/libstogir-jvm.dylib")
for p in services runtime meta hotspot code code.site common aarch64 hotspot.aarch64; do stogir_options+=(--add-exports "jdk.internal.vm.ci/jdk.vm.ci.$p=ALL-UNNAMED"); done
stogir_classes="$here/build/classes"
