package stogir;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import jdk.vm.ci.code.BytecodeFrame;
import jdk.vm.ci.code.CompilationRequest;
import jdk.vm.ci.code.CompilationRequestResult;
import jdk.vm.ci.code.DebugInfo;
import jdk.vm.ci.code.Location;
import jdk.vm.ci.code.Register;
import jdk.vm.ci.code.StackSlot;
import jdk.vm.ci.code.site.Call;
import jdk.vm.ci.code.site.DataPatch;
import jdk.vm.ci.code.site.DataSectionReference;
import jdk.vm.ci.code.site.ExceptionHandler;
import jdk.vm.ci.code.site.Infopoint;
import jdk.vm.ci.code.site.InfopointReason;
import jdk.vm.ci.code.site.Mark;
import jdk.vm.ci.code.site.Site;
import jdk.vm.ci.hotspot.HotSpotCompilationRequest;
import jdk.vm.ci.hotspot.HotSpotCompilationRequestResult;
import jdk.vm.ci.hotspot.HotSpotCompiledCode;
import jdk.vm.ci.hotspot.HotSpotCompiledNmethod;
import jdk.vm.ci.hotspot.HotSpotForeignCallTarget;
import jdk.vm.ci.hotspot.HotSpotJVMCIRuntime;
import jdk.vm.ci.hotspot.HotSpotReferenceMap;
import jdk.vm.ci.hotspot.HotSpotResolvedJavaMethod;
import jdk.vm.ci.hotspot.HotSpotVMConfigStore;
import jdk.vm.ci.meta.Assumptions;
import jdk.vm.ci.meta.DeoptimizationAction;
import jdk.vm.ci.meta.DeoptimizationReason;
import jdk.vm.ci.meta.JavaConstant;
import jdk.vm.ci.meta.JavaKind;
import jdk.vm.ci.meta.JavaValue;
import jdk.vm.ci.meta.ResolvedJavaMethod;
import jdk.vm.ci.meta.PlatformKind;
import jdk.vm.ci.meta.PrimitiveConstant;
import jdk.vm.ci.meta.Value;
import jdk.vm.ci.meta.ValueKind;
import jdk.vm.ci.runtime.JVMCICompiler;
import jdk.vm.ci.runtime.JVMCICompilerFactory;
import jdk.vm.ci.runtime.JVMCIRuntime;
import jdk.vm.ci.services.JVMCIServiceLocator;

/**
 * What HotSpot needs to have a compiler that is written in Coil, and nothing more: it
 * answers the compiler's questions about methods and the VM (ask, bytes, named), and
 * turns what the compiler gives back into an nmethod. The compiler is
 * libstogir-jvm (src/), found by the property stogir.library.
 */
public final class Glue extends JVMCIServiceLocator {
    @Override
    public <S> S getProvider(Class<S> service) {
        return service == JVMCICompilerFactory.class ? service.cast(new Factory()) : null;
    }

    static final class Factory implements JVMCICompilerFactory {
        public String getCompilerName() { return "stogir"; }
        public JVMCICompiler createCompiler(JVMCIRuntime runtime) {
            System.load(System.getProperty("stogir.library"));
            return new Compiler((HotSpotJVMCIRuntime) runtime);
        }
    }

    /** What a value is, to JVMCI: its kind on the machine. */
    static final class Kind extends ValueKind<Kind> {
        Kind(PlatformKind kind) { super(kind); }
        @Override public Kind changeType(PlatformKind kind) { return new Kind(kind); }
    }

    /** The Coil compiler: what to install, or null with the reason in the request. */
    static native long[] compile(Request request);

    static final class Compiler implements JVMCICompiler {
        final HotSpotJVMCIRuntime runtime;
        Compiler(HotSpotJVMCIRuntime runtime) { this.runtime = runtime; }

        public CompilationRequestResult compileMethod(CompilationRequest r) {
            HotSpotCompilationRequest request = (HotSpotCompilationRequest) r;
            Request q = new Request(runtime, request);
            try {
                long[] made = compile(q);
                if (made == null) return HotSpotCompilationRequestResult.failure(q.reason, q.retry);
                q.install(made);
                return HotSpotCompilationRequestResult.success(0);
            } catch (Throwable t) {
                return HotSpotCompilationRequestResult.failure(t.toString(), false);
            }
        }
    }

    /** One compile. What it asks about is numbered in `handles`; the method is 0. */
    public static final class Request {
        final HotSpotJVMCIRuntime runtime;
        final HotSpotCompilationRequest request;
        final HotSpotVMConfigStore config;
        final List<Object> handles = new ArrayList<>();
        String reason = "declined";
        boolean retry;

        Request(HotSpotJVMCIRuntime runtime, HotSpotCompilationRequest request) {
            this.runtime = runtime;
            this.request = request;
            this.config = runtime.getConfigStore();
            handles.add(request.getMethod());
        }

        HotSpotResolvedJavaMethod method(long h) { return (HotSpotResolvedJavaMethod) handles.get((int) h); }

        // What the compiler asks, by number (src/glue.coil).
        static final int ENTRY_BCI = 1, MAX_LOCALS = 2, MAX_STACK = 3, IS_STATIC = 4, HANDLERS = 5, ID = 6, SYNCHRONIZED = 7,
            CONSTANT_KIND = 8, CONSTANT_BITS = 9, TRAP = 10, ARRAY_BASE = 11, ARRAY_SCALE = 12, LEFT = 13;
        static final int CODE = 1, SIGNATURE = 2, NAME = 3;
        static final int FIELD = 1, CONSTANT = 2, ADDRESS = 3, FLAG = 4, DECLINE = 5, RETRY = 6, PRINT = 7;

        public long ask(int what, long a, long b) {
            switch (what) {
                case ENTRY_BCI: return request.getEntryBCI();
                case MAX_LOCALS: return method(a).getMaxLocals();
                case MAX_STACK: return method(a).getMaxStackSize();
                case IS_STATIC: return method(a).isStatic() ? 1 : 0;
                case HANDLERS: return method(a).getExceptionHandlers().length;
                case ID: return request.getId();
                case SYNCHRONIZED: return method(a).isSynchronized() ? 1 : 0;
                // Entry b of a's constant pool, if it is a number: its kind (as JavaKind
                // numbers them; -1 if it is something else) and its bits.
                case CONSTANT_KIND: {
                    Object c = method(a).getConstantPool().lookupConstant((int) b);
                    return c instanceof PrimitiveConstant ? ((PrimitiveConstant) c).getJavaKind().ordinal() : -1;
                }
                case CONSTANT_BITS: return ((PrimitiveConstant) method(a).getConstantPool().lookupConstant((int) b)).getRawValue();
                // What HotSpot is told when compiled code goes back to the interpreter: why
                // (a, as DeoptimizationReason numbers them) and what then (b, as
                // DeoptimizationAction does).
                case TRAP: return runtime.getHostJVMCIBackend().getMetaAccess()
                    .encodeDeoptActionAndReason(DeoptimizationAction.values()[(int) b], DeoptimizationReason.values()[(int) a], 0).asInt();
                // Where the elements of an array of kind a begin, and how far apart they are.
                case ARRAY_BASE: return runtime.getHostJVMCIBackend().getMetaAccess().getArrayBaseOffset(JavaKind.values()[(int) a]);
                case ARRAY_SCALE: return runtime.getHostJVMCIBackend().getMetaAccess().getArrayIndexScale(JavaKind.values()[(int) a]);
                // How often method a's compiled code went back to the interpreter for reason b.
                case LEFT: return method(a).getProfilingInfo().getDeoptimizationCount(DeoptimizationReason.values()[(int) b]);
                default: throw new IllegalArgumentException("no question " + what);
            }
        }

        public byte[] bytes(int what, long a) {
            switch (what) {
                case CODE: return method(a).getCode();
                case SIGNATURE: return method(a).getSignature().toMethodDescriptor().getBytes(StandardCharsets.UTF_8);
                case NAME: return method(a).format("%H.%n%P").getBytes(StandardCharsets.UTF_8);
                default: throw new IllegalArgumentException("no question " + what);
            }
        }

        /** A value of the VM's by its name; Long.MIN_VALUE if it has none of that name. */
        public long named(int what, byte[] name) {
            String n = new String(name, StandardCharsets.UTF_8);
            Object v = null;
            switch (what) {
                case FIELD: {
                    jdk.vm.ci.hotspot.VMField f = config.getFields().get(n);
                    if (f == null) return Long.MIN_VALUE;
                    return f.isStatic() ? ((Number) f.value).longValue() : f.offset;
                }
                case CONSTANT: v = config.getConstants().get(n); break;
                case ADDRESS: v = config.getAddresses().get(n); break;
                case FLAG: v = config.getFlags().containsKey(n) ? config.getFlags().get(n).value : null; break;
                case DECLINE: reason = n; return 0;
                case RETRY: reason = n; retry = true; return 0;
                case PRINT: System.err.println(n); return 0;
                default: throw new IllegalArgumentException("no question " + what);
            }
            if (v == null) return Long.MIN_VALUE;
            if (v instanceof Boolean) return ((Boolean) v) ? 1 : 0;
            return ((Number) v).longValue();
        }

        // ---- what is installed -----------------------------------------------------------
        // In words (src/out.coil): the code's size, the frame's, where in it the deopt
        // rescue slot is (-1 for none), the data section's size, how many sites; the
        // code and the data, eight bytes to a word; then sites, each a kind and its pc.
        static final int MARK = 1, FOREIGN = 2, DATA = 3, SAFEPOINT = 4, HANDLER = 5;
        long[] w;
        int at;
        long next() { return w[at++]; }

        void install(long[] made) {
            w = made;
            at = 0;
            int codeSize = (int) next(), frameSize = (int) next(), rescue = (int) next(), dataSize = (int) next(), sites = (int) next();
            byte[] code = bytesOf(codeSize);
            byte[] data = bytesOf(dataSize);
            List<Site> all = new ArrayList<>();
            List<DataPatch> dataPatches = new ArrayList<>();
            for (int i = 0; i < sites; i++) {
                int kind = (int) next(), pc = (int) next();
                switch (kind) {
                    case MARK: all.add(new Mark(pc, (int) next())); break;
                    case FOREIGN: {
                        long target = next();
                        all.add(new Call(new HotSpotForeignCallTarget(target), pc, 4, true, null));
                        break;
                    }
                    case DATA: {
                        DataSectionReference ref = new DataSectionReference();
                        ref.setOffset((int) next());
                        all.add(new DataPatch(pc, ref));
                        break;
                    }
                    case SAFEPOINT: all.add(new Infopoint(pc, debugInfo(), InfopointReason.SAFEPOINT)); break;
                    case HANDLER: all.add(new ExceptionHandler(pc, (int) next())); break;
                    default: throw new IllegalStateException("no site of kind " + kind);
                }
            }
            HotSpotResolvedJavaMethod m = method(0);
            String dump = System.getProperty("stogir.dump");
            if (dump != null) {
                try {
                    java.nio.file.Files.write(java.nio.file.Path.of(dump, m.format("%H.%n").replace('/', '.') + ".bin"), code);
                } catch (java.io.IOException e) {
                    throw new RuntimeException(e);
                }
            }
            HotSpotCompiledNmethod nm = new HotSpotCompiledNmethod(m.format("%H.%n"), code, code.length, all.toArray(new Site[0]),
                new Assumptions.Assumption[0], new ResolvedJavaMethod[] {m}, new HotSpotCompiledCode.Comment[0], data, 16,
                dataPatches.toArray(new DataPatch[0]), false, frameSize,
                rescue < 0 ? null : StackSlot.get(kindOf(JavaKind.Long), rescue, false), m, request.getEntryBCI(), request.getId(),
                request.getJvmciEnv(), false);
            runtime.getHostJVMCIBackend().getCodeCache().installCode(m, nm, null, null, true);
        }

        byte[] bytesOf(int n) {
            byte[] b = new byte[n];
            for (int i = 0; i < n; i += 8) {
                long x = next();
                for (int k = 0; k < 8 && i + k < n; k++) b[i + k] = (byte) (x >>> (8 * k));
            }
            return b;
        }

        // A frame state: frames from the outermost, each its method, bci, locals and stack;
        // then the references, each where it is (as a slot's place is) and its size.
        DebugInfo debugInfo() {
            int frames = (int) next();
            BytecodeFrame frame = null;
            for (int f = 0; f < frames; f++) {
                HotSpotResolvedJavaMethod m = method(next());
                int bci = (int) next(), locals = (int) next(), stack = (int) next();
                JavaValue[] values = new JavaValue[locals + stack];
                JavaKind[] kinds = new JavaKind[locals + stack];
                for (int i = 0; i < values.length; i++) {
                    kinds[i] = JavaKind.values()[(int) next()];
                    values[i] = value(kinds[i]);
                }
                frame = new BytecodeFrame(frame, m, bci, false, false, values, kinds, locals, stack, 0);
            }
            int refs = (int) next();
            Location[] objects = new Location[refs];
            int[] sizes = new int[refs];
            // Each where (2, a register by JVMCI's number; 3, bytes above sp), and its size.
            for (int i = 0; i < refs; i++) {
                long where = next(), x = next();
                objects[i] = where == 2
                    ? Location.register(runtime.getHostJVMCIBackend().getTarget().arch.getRegisters().get((int) x))
                    : Location.stack((int) x);
                sizes[i] = (int) next();
            }
            DebugInfo info = new DebugInfo(frame);
            info.setReferenceMap(new HotSpotReferenceMap(objects, new Location[refs], sizes, 8));
            return info;
        }

        // Where a value is: 0 nowhere, 1 a constant, 2 a register (JVMCI's number), 3 a stack
        // slot, so many bytes above sp.
        JavaValue value(JavaKind kind) {
            int where = (int) next();
            long x = next();
            switch (where) {
                case 0: return Value.ILLEGAL;
                case 1: return constant(kind, x);
                case 2: return runtime.getHostJVMCIBackend().getTarget().arch.getRegisters().get((int) x).asValue(kindOf(kind));
                case 3: return StackSlot.get(kindOf(kind), (int) x, false);
                default: throw new IllegalStateException("no place of kind " + where);
            }
        }

        Kind kindOf(JavaKind kind) { return new Kind(runtime.getHostJVMCIBackend().getTarget().arch.getPlatformKind(kind)); }

        static JavaConstant constant(JavaKind kind, long x) {
            switch (kind) {
                case Boolean: case Byte: case Short: case Char: case Int: return JavaConstant.forPrimitive(kind, x);
                case Long: return JavaConstant.forLong(x);
                case Float: return JavaConstant.forFloat(Float.intBitsToFloat((int) x));
                case Double: return JavaConstant.forDouble(Double.longBitsToDouble(x));
                case Object: if (x == 0) return JavaConstant.NULL_POINTER;
                default: throw new IllegalStateException("no constant of kind " + kind);
            }
        }
    }
}
