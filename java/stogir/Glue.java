package stogir;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import jdk.vm.ci.meta.SpeculationLog;

import jdk.vm.ci.code.BytecodeFrame;
import jdk.vm.ci.code.CompilationRequest;
import jdk.vm.ci.code.CompilationRequestResult;
import jdk.vm.ci.code.DebugInfo;
import jdk.vm.ci.code.Location;
import jdk.vm.ci.code.Register;
import jdk.vm.ci.code.StackLockValue;
import jdk.vm.ci.code.VirtualObject;
import jdk.vm.ci.code.StackSlot;
import jdk.vm.ci.code.site.Call;
import jdk.vm.ci.code.site.ConstantReference;
import jdk.vm.ci.code.site.DataPatch;
import jdk.vm.ci.code.site.DataSectionReference;
import jdk.vm.ci.code.site.Infopoint;
import jdk.vm.ci.code.site.InfopointReason;
import jdk.vm.ci.code.site.Mark;
import jdk.vm.ci.code.site.Site;
import jdk.vm.ci.hotspot.HotSpotCompilationRequest;
import jdk.vm.ci.hotspot.HotSpotCompilationRequestResult;
import jdk.vm.ci.hotspot.HotSpotCompiledCode;
import jdk.vm.ci.hotspot.HotSpotCompiledNmethod;
import jdk.vm.ci.hotspot.HotSpotJVMCIRuntime;
import jdk.vm.ci.hotspot.HotSpotObjectConstant;
import jdk.vm.ci.hotspot.HotSpotReferenceMap;
import jdk.vm.ci.hotspot.HotSpotResolvedJavaField;
import jdk.vm.ci.hotspot.HotSpotResolvedJavaMethod;
import jdk.vm.ci.hotspot.HotSpotResolvedObjectType;
import jdk.vm.ci.hotspot.HotSpotVMConfigStore;
import jdk.vm.ci.meta.Assumptions;
import jdk.vm.ci.meta.DeoptimizationAction;
import jdk.vm.ci.meta.DeoptimizationReason;
import jdk.vm.ci.meta.ConstantReflectionProvider;
import jdk.vm.ci.meta.ExceptionHandler;
import jdk.vm.ci.meta.JavaConstant;
import jdk.vm.ci.meta.JavaField;
import jdk.vm.ci.meta.JavaKind;
import jdk.vm.ci.meta.JavaMethod;
import jdk.vm.ci.meta.JavaType;
import jdk.vm.ci.meta.JavaTypeProfile;
import jdk.vm.ci.meta.JavaValue;
import jdk.vm.ci.meta.MethodHandleAccessProvider;
import jdk.vm.ci.meta.ResolvedJavaMethod;
import jdk.vm.ci.meta.ResolvedJavaType;
import jdk.vm.ci.meta.VMConstant;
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

    /** To read where the VM has a class's own structure, which its java.lang.Class says. */
    static final sun.misc.Unsafe unsafe;
    static {
        try {
            java.lang.reflect.Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            f.setAccessible(true);
            unsafe = (sun.misc.Unsafe) f.get(null);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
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
            } catch (jdk.vm.ci.code.BailoutException t) {
                // Something it was assumed of changed meanwhile: then it is compiled again.
                return HotSpotCompilationRequestResult.failure(t.toString(), !t.isPermanent());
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
        /** What was guessed wrong of the method compiled, which the VM keeps, and what is guessed now. */
        final SpeculationLog guesses;
        /** Which of those are arrays whose elements stay once they are not null, and how many arrays deep. */
        final java.util.Map<Long, Integer> stable = new java.util.HashMap<>();
        final java.util.HashMap<Object, Integer> numbers = new java.util.HashMap<>();
        String reason = "declined";
        boolean retry;

        Request(HotSpotJVMCIRuntime runtime, HotSpotCompilationRequest request) {
            this.runtime = runtime;
            this.request = request;
            this.config = runtime.getConfigStore();
            handle(request.getMethod());
            guesses = request.getMethod().getSpeculationLog();
        }

        /** Something taken to be so of an instruction of a method, inlined or not. */
        record Guess(HotSpotResolvedJavaMethod method, int what) implements SpeculationLog.SpeculationReason {
            public SpeculationLog.SpeculationReasonEncoding encode(java.util.function.Supplier<SpeculationLog.SpeculationReasonEncoding> made) {
                SpeculationLog.SpeculationReasonEncoding e = made.get();
                e.addMethod(method);
                e.addInt(what);
                return e;
            }
        }

        HotSpotResolvedJavaMethod method(long h) { return (HotSpotResolvedJavaMethod) handles.get((int) h); }

        // The compiler works in the program's heap, which that may have filled: there is room
        // again, or the program ends of it, as it would have without a compiler.
        static void waitForRoom() {
            unsafe.park(false, 10_000_000);    // Thread.sleep makes an object.
        }

        // What the compiler asks, by number (src/glue.coil).
        static final int ENTRY_BCI = 1, MAX_LOCALS = 2, MAX_STACK = 3, IS_STATIC = 4, HANDLERS = 5, ID = 6, SYNCHRONIZED = 7,
            CONSTANT_KIND = 8, CONSTANT_BITS = 9, TRAP = 10, ARRAY_BASE = 11, ARRAY_SCALE = 12, LEFT = 13,
            CONSTANT_OBJECT = 14, FIELD_AT = 15, FIELD_FACT = 16, FIELD_VALUE = 17, CALLEE_AT = 18, CALLEE_FACT = 19,
            TYPE_AT = 20, TYPE_FACT = 21, TYPE_ARRAY = 22, PRIMITIVE_ARRAY = 23, HANDLER_FACT = 24, METHOD_FACT = 25, APPENDIX = 26, ONLY = 27, RECEIVER = 28, CONCRETE = 29, EXECUTIONS = 30, INLINED = 31,
            HELD_FIELD = 32, HELD_FACT = 33, TARGET = 34, TYPE_OF = 35, NAMED_TYPE = 36, EXTENDS = 37, WENT = 38, HELD_ELEMENT = 39, CODE_METHOD = 40, WITHIN = 41, DECLARED = 42, ELEMENT = 43, ONLY_OF = 44, BOX = 45, CACHE = 46, LENGTH = 47, VTABLE = 48, THREW = 49, STAYS = 50, GUESS = 51, HOLDS = 52, SWITCHED = 53;
        final Assumptions assumptions = new Assumptions();
        final java.util.Set<ResolvedJavaMethod> inlined = new java.util.LinkedHashSet<>();
        final java.util.Set<HotSpotResolvedObjectType> named = new java.util.LinkedHashSet<>(); // whose Klass the code may have in it
        static final int CODE = 1, SIGNATURE = 2, NAME = 3, TYPE_NAME = 4;
        static final int FIELD = 1, CONSTANT = 2, ADDRESS = 3, FLAG = 4, DECLINE = 5, RETRY = 6, PRINT = 7, INTRINSIC = 8, OFFSET = 9;

        public long ask(int what, long a, long b) {
            for (;;) try { return askOnce(what, a, b); } catch (OutOfMemoryError e) { waitForRoom(); }
        }
        // What the last switch asked of was seen to do.
        private long switchOf = -1, switchAt, switchAll;
        private double[] switchWent;
        private long askOnce(int what, long a, long b) {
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
                // Entry b of a's constant pool, a string or a class, as a reference.
                case CONSTANT_OBJECT: {
                    Object c = method(a).getConstantPool().lookupConstant((int) b);
                    if (c instanceof ResolvedJavaType) c = reflection().asJavaClass((ResolvedJavaType) c);
                    return c instanceof HotSpotObjectConstant ? handle(c) : -1;
                }
                // What instruction (b & 255) of method a names by entry b >> 8: -1 if that is
                // not known yet, or its class is not ready, which the interpreter sees to.
                case FIELD_AT: {
                    int opcode = (int) (b & 255);
                    JavaField f = method(a).getConstantPool().lookupField((int) (b >> 8), method(a), opcode);
                    if (!(f instanceof HotSpotResolvedJavaField)) return -1;
                    HotSpotResolvedJavaField r = (HotSpotResolvedJavaField) f;
                    boolean isStatic = opcode == 178 || opcode == 179;
                    if (r.isStatic() != isStatic || (isStatic && !r.getDeclaringClass().isInitialized())) return -1;
                    return handle(r);
                }
                case FIELD_FACT: {
                    HotSpotResolvedJavaField f = (HotSpotResolvedJavaField) handles.get((int) a);
                    switch ((int) b) {
                        case 0: return f.getOffset();
                        case 1: return f.getJavaKind().ordinal();
                        case 2: return f.isVolatile() ? 1 : 0;
                        case 3: return f.isFinal() ? 1 : 0;
                        // Whether it is what a java.lang.ref.Reference refers to.
                        case 6: return f.getName().equals("referent") && f.getDeclaringClass().getName().equals("Ljava/lang/ref/Reference;") ? 1 : 0;
                        case 4: return handle(reflection().asJavaClass(f.getDeclaringClass()));
                        // Whether its value is known for good: 1 a number, 2 null, 3 an object.
                        case 5: {
                            if (!f.isStatic() || !f.isFinal()) return 0;
                            JavaConstant c = reflection().readFieldValue(f, null);
                            return c == null ? 0 : c.getJavaKind() != JavaKind.Object ? 1 : c.isNull() ? 2 : 3;
                        }
                        default: throw new IllegalArgumentException("no fact " + b + " of a field");
                    }
                }
                // That value: a number's bits, or a reference.
                case FIELD_VALUE: {
                    JavaConstant c = reflection().readFieldValue((HotSpotResolvedJavaField) handles.get((int) a), null);
                    return c instanceof PrimitiveConstant ? ((PrimitiveConstant) c).getRawValue() : handle(c);
                }
                case CALLEE_AT: {
                    int opcode = (int) (b & 255);
                    JavaMethod m = method(a).getConstantPool().lookupMethod((int) (b >> 8), opcode, method(a));
                    if (!(m instanceof HotSpotResolvedJavaMethod)) return -1;
                    HotSpotResolvedJavaMethod r = (HotSpotResolvedJavaMethod) m;
                    // What stands for the call of a method handle or an invokedynamic, once linked.
                    if (opcode == 186 || (opcode == 182 && r.isStatic())) return handle(r);
                    if (r.isStatic() != (opcode == 184) || (r.isStatic() && !r.getDeclaringClass().isInitialized())) return -1;
                    return handle(r);
                }
                case CALLEE_FACT: switch ((int) b) {
                    // Whether whatever receiver it is called on, this is what runs.
                    case 0: return method(a).canBeStaticallyBound() ? 1 : 0;
                    case 1: return method(a).isStatic() ? 1 : 0;
                    case 2: return method(a).isJavaLangObjectInit() ? 1 : 0;
                    // How much bytecode it is, or -1 if it is not to be inlined; whether it should be.
                    case 3: {
                        HotSpotResolvedJavaMethod m = method(a);
                        return m.isNative() || m.isAbstract() || !m.getDeclaringClass().isLinked() || !m.canBeInlined() ? -1 : m.getCodeSize();
                    }
                    case 4: return method(a).shouldBeInlined() ? 1 : 0;
                    // The VM's number for it if it is one it knows by name, or 0.
                    case 5: return method(a).intrinsicId();
                    // Whether the JVM made it of a LambdaForm: all of it is there to be seen through.
                    case 6: return form(method(a)) ? 1 : 0;
                    // How many bytes of code it has of its own now, or 0.
                    case 10: { Integer n = method(a).hasCompiledCode() ? sizes.get(method(a)) : null; return n == null ? 0 : n; }
                    // Whether the interpreter counted anything in it: it does once it ran it some hundred times.
                    case 9: return method(a).getProfilingInfo() instanceof jdk.vm.ci.meta.DefaultProfilingInfo ? 0 : 1;
                    // Whether it is of an exception's class.
                    case 8: return runtime.getHostJVMCIBackend().getMetaAccess().lookupJavaType(Throwable.class).isAssignableFrom(method(a).getDeclaringClass()) ? 1 : 0;
                    // Which of the calls by a method handle it is: 1 invokeBasic, 2 linkToStatic,
                    // 3 linkToSpecial, 4 linkToVirtual, 5 linkToInterface, or 0.
                    case 7: {
                        MethodHandleAccessProvider.IntrinsicMethod i = reflection().getMethodHandleAccess().lookupMethodHandleIntrinsic(method(a));
                        if (i == null) return 0;
                        switch (i) {
                            case INVOKE_BASIC: return 1;
                            case LINK_TO_STATIC: return 2;
                            case LINK_TO_SPECIAL: return 3;
                            case LINK_TO_VIRTUAL: return 4;
                            case LINK_TO_INTERFACE: return 5;
                            default: return 0;
                        }
                    }
                    default: throw new IllegalArgumentException("no fact " + b + " of a method that is called");
                }
                // The one method a call of a can go to as classes are now, or -1. When that
                // changes, HotSpot throws the code away.
                case ONLY: {
                    HotSpotResolvedJavaMethod m = method(a);
                    Assumptions.AssumptionResult<ResolvedJavaMethod> r = m.getDeclaringClass().findUniqueConcreteMethod(m);
                    if (r == null || !r.canRecordTo(assumptions)) return -1;
                    r.recordTo(assumptions);
                    return handle(r.getResult());
                }
                // The same if the receiver is of class b or one that extends it.
                case ONLY_OF: {
                    HotSpotResolvedObjectType t = (HotSpotResolvedObjectType) handles.get((int) b);
                    if (t.isArray() || t.isInterface() || !t.isLinked()) return -1;
                    ResolvedJavaMethod m = t.resolveMethod(method(a), method(a).getDeclaringClass());
                    if (m == null || m.isStatic()) return -1;
                    if (m.canBeStaticallyBound()) return m.isAbstract() ? -1 : handle(m);
                    Assumptions.AssumptionResult<ResolvedJavaMethod> r = t.findUniqueConcreteMethod(m);
                    if (r == null || !r.canRecordTo(assumptions)) return -1;
                    r.recordTo(assumptions);
                    return handle(r.getResult());
                }
                // The class any object is of that field a holds (b -2), that method a returns (-1),
                // or that it takes as argument b, the receiver first if it has one: that or one that
                // extends it. -1 if that says nothing. What is declared to be of an interface may be
                // of any class: nobody checks.
                case DECLARED: {
                    if (b == -2) {
                        HotSpotResolvedJavaField f = (HotSpotResolvedJavaField) handles.get((int) a);
                        return f.getType() instanceof ResolvedJavaType ? bound((ResolvedJavaType) f.getType()) : -1;
                    }
                    HotSpotResolvedJavaMethod m = method(a);
                    if (form(m)) return -1;
                    if (b >= 0 && !m.isStatic()) {
                        if (b == 0) return bound(m.getDeclaringClass());
                        b--;
                    }
                    jdk.vm.ci.meta.JavaType t = b < 0 ? m.getSignature().getReturnType(m.getDeclaringClass()) : m.getSignature().getParameterType((int) b, m.getDeclaringClass());
                    return t instanceof ResolvedJavaType ? bound((ResolvedJavaType) t) : -1;
                }
                // The same of what an array of class a holds.
                case ELEMENT: {
                    ResolvedJavaType t = ((ResolvedJavaType) handles.get((int) a)).getComponentType();
                    return t == null ? -1 : bound(t);
                }
                // What an array of class a holds, as JavaKind numbers it, or -1 if a is no array.
                case HOLDS: {
                    JavaType t = ((ResolvedJavaType) handles.get((int) a)).getComponentType();
                    return t == null ? -1 : t.getJavaKind().ordinal();
                }
                // Of the receivers at a call (b >> 8) in a, seen by the interpreter: how many
                // classes it has (0); how many of a thousand were of others (1); the kth class by how
                // many were of it (2 k + 2), -1 if there is none; how many of a thousand those were.
                case RECEIVER: {
                    JavaTypeProfile p = method(a).getProfilingInfo().getTypeProfile((int) (b >> 8));
                    JavaTypeProfile.ProfiledType[] types = p == null ? new JavaTypeProfile.ProfiledType[0] : p.getTypes();
                    int k = (int) (b & 255) / 2 - 1;
                    switch ((int) (b & 255)) {
                        case 0: return types.length;
                        case 1: return p == null ? 1000 : (long) Math.ceil(p.getNotRecordedProbability() * 1000);
                        default:
                            if (k >= types.length) return (b & 1) == 0 ? -1 : 0;
                            return (b & 1) == 0 ? handle(types[k].getType()) : (long) (types[k].getProbability() * 1000);
                    }
                }
                // What a call of a does if the receiver is of just class b, or -1.
                case CONCRETE: {
                    // As the class that calls it may: that of method b >> 32.
                    ResolvedJavaMethod m = ((ResolvedJavaType) handles.get((int) b)).resolveConcreteMethod(method(a), method(b >> 32).getDeclaringClass());
                    return m == null || m.isAbstract() ? -1 : handle(m);
                }
                // How often instruction b of a was done, as far as the interpreter counted; -1 if it did not.
                case EXECUTIONS: return method(a).getProfilingInfo().getExecutionCount((int) b);
                // How often the branch at b >> 1 in a went to its target (b & 1 is 1) and on (0), as far as
                // the interpreter counted; -1 if it did not.
                case WENT: {
                    jdk.vm.ci.meta.ProfilingInfo p = method(a).getProfilingInfo();
                    double there = p.getBranchTakenProbability((int) (b >> 1));
                    long all = p.getExecutionCount((int) (b >> 1));
                    if (there < 0 || all <= 0) return -1;
                    long went = Math.round(there * all);
                    return (b & 1) == 1 ? went : all - went;
                }
                // How often the switch at b >> 16 in a went by its case b & 65535, and after the last its
                // default, as far as the interpreter counted; -1 if it did not.
                case SWITCHED: {
                    if (switchOf != a || switchAt != b >> 16) {
                        jdk.vm.ci.meta.ProfilingInfo p = method(a).getProfilingInfo();
                        switchOf = a;
                        switchAt = b >> 16;
                        switchWent = p.getSwitchProbabilities((int) (b >> 16));
                        switchAll = p.getExecutionCount((int) (b >> 16));
                    }
                    int k = (int) (b & 65535);
                    if (switchWent == null || switchAll <= 0 || k >= switchWent.length) return -1;
                    return switchWent[k] <= 0 ? 0 : Math.max(1, Math.round(switchWent[k] * switchAll));
                }
                // Method a goes into the code (b 0); how many did (1).
                case INLINED: {
                    if (b == 0) inlined.add(method(a));
                    return inlined.size();
                }
                // What call b in a passes after what the bytecode does, or -1 for nothing.
                case APPENDIX: {
                    JavaConstant c = method(a).getConstantPool().lookupAppendix((int) (b >> 8), (int) (b & 255));
                    return c == null || c.isNull() ? -1 : handle(c);
                }
                case TYPE_AT: {
                    JavaType t = method(a).getConstantPool().lookupType((int) (b >> 8), (int) (b & 255));
                    return t instanceof HotSpotResolvedObjectType ? handle(t) : -1;
                }
                case TYPE_FACT: {
                    HotSpotResolvedObjectType t = (HotSpotResolvedObjectType) handles.get((int) a);
                    switch ((int) b) {
                        case 0: named.add(t); return unsafe.getLong(runtime.getMirror(t), ((Number) config.getFields().get("java_lang_Class::_klass_offset").value).longValue());
                        // The size of one, if `new` makes one without more ado; else 0.
                        case 1: return t.isArray() || t.isInterface() || t.isAbstract() || !t.isInitialized()
                            || t.layoutHelper() <= 0 || (t.layoutHelper() & 1) != 0 ? 0 : t.instanceSize();
                        // Where a class that extends it has it, among its own.
                        case 2: return t.superCheckOffset();
                        // Whether nothing extends it.
                        case 3: return t.isLeaf() ? 1 : 0;
                        // How many fields one has, if it may be kept apart from the heap for as long as
                        // nothing else sees it; else -1. The VM itself knows threads and references.
                        case 4: return t.hasFinalizer() || known(Thread.class).isAssignableFrom(t) || known(java.lang.ref.Reference.class).isAssignableFrom(t)
                            || known(ClassLoader.class).isAssignableFrom(t) ? -1 : t.getInstanceFields(true).length;
                        // Of each where it is, its kind, and it.
                        default: {
                            if (b < 8) throw new IllegalArgumentException("no fact " + b + " of a type");
                            HotSpotResolvedJavaField f = (HotSpotResolvedJavaField) t.getInstanceFields(true)[(int) (b - 8) / 3];
                            return (b - 8) % 3 == 0 ? f.getOffset() : (b - 8) % 3 == 1 ? f.getJavaKind().ordinal() : handle(f);
                        }
                    }
                }
                // The type of an array of a; of a primitive kind a.
                case TYPE_ARRAY: return handle(((HotSpotResolvedObjectType) handles.get((int) a)).getArrayClass());
                case PRIMITIVE_ARRAY: return handle(runtime.getHostJVMCIBackend().getMetaAccess()
                    .lookupJavaType(java.lang.reflect.Array.newInstance(JavaKind.values()[(int) a].toJavaClass(), 0).getClass()));
                // Handler b >> 2 of method a: where what it is for begins and ends, and it.
                case HANDLER_FACT: {
                    ExceptionHandler h = method(a).getExceptionHandlers()[(int) (b >> 2)];
                    if ((b & 3) != 3) return (b & 3) == 0 ? h.getStartBCI() : (b & 3) == 1 ? h.getEndBCI() : h.getHandlerBCI();
                    // What it catches: a type, -1 for anything, -2 for one that is not there yet.
                    JavaType t = h.getCatchType();
                    return h.isCatchAll() ? -1 : t instanceof HotSpotResolvedObjectType ? handle(t) : -2;
                }
                // What field a of the object b holds, if that is so for good, or -1.
                case HELD_FIELD: {
                    HotSpotResolvedJavaField f = (HotSpotResolvedJavaField) handles.get((int) a);
                    JavaConstant o = (JavaConstant) handles.get((int) b);
                    // What a call site goes to may be changed: then HotSpot throws the code away.
                    if (f.getName().equals("target") && f.getDeclaringClass().getName().equals("Ljava/lang/invoke/CallSite;")) {
                        JavaConstant to = ((HotSpotObjectConstant) o).getCallSiteTarget(assumptions);
                        return to == null || to.isNull() ? -1 : handle(to);
                    }
                    if (f.isStatic() || !(f.isStable() || (f.isFinal() && trusted((HotSpotResolvedObjectType) f.getDeclaringClass())))) return -1;
                    JavaConstant c = reflection().readFieldValue(f, o);
                    if (c == null || (!f.isFinal() && c.isDefaultForKind())) return -1;
                    long h = handle(c);
                    if (f.isStable() && f.getType().isArray()) stable.put(h, f.getType().getName().lastIndexOf('[') + 1);
                    return h;
                }
                // The class of which method a, a valueOf, gives an object.
                case BOX: return handle(method(a).getDeclaringClass());
                // The array of the objects of class a that valueOf always gives the same of, or -1.
                case CACHE: {
                    String name = ((ResolvedJavaType) handles.get((int) a)).toJavaName(), last = name.substring(name.lastIndexOf('.') + 1);
                    if (last.equals("Float") || last.equals("Double")) return -1;
                    ResolvedJavaType t;
                    try { t = known(Class.forName(name + "$" + last + "Cache")); }
                    catch (ClassNotFoundException e) { throw new IllegalStateException("no cache of " + name, e); }
                    for (jdk.vm.ci.meta.ResolvedJavaField f : t.getStaticFields())
                        if (f.getName().equals("cache")) return handle(reflection().readFieldValue(f, null));
                    throw new IllegalStateException("no cache in " + t);
                }
                // How long the array a is.
                // How long the array a is, or -1 if that is no array.
                case LENGTH: {
                    Integer n = reflection().readArrayLength((JavaConstant) handles.get((int) a));
                    return n == null ? -1 : n;
                }
                // The int that is element b of the array a now.
                // Guess b (which instruction, and by the low byte what of it) of method a, as a trap
                // tells the VM of it; or 0 if this compiled method made it before and it was wrong.
                case GUESS: {
                    Guess g = new Guess(method(a), (int) b);
                    return !guesses.maySpeculate(g) ? 0 : ((jdk.vm.ci.hotspot.HotSpotSpeculationLog.HotSpotSpeculation) guesses.speculate(g)).getEncoding().asLong();
                }
                // Element b of the array a, if that stays as it is now that it is not null: the
                // JDK says so of what some of its fields have (@Stable). Or -1.
                case STAYS: {
                    Integer deep = stable.get(a);
                    if (deep == null) return -1;
                    JavaConstant array = (JavaConstant) handles.get((int) a);
                    if (b < 0 || b >= reflection().readArrayLength(array)) return -1;
                    JavaConstant c = reflection().readArrayElement(array, (int) b);
                    if (c == null || c.getJavaKind() != JavaKind.Object || c.isNull()) return -1;
                    long h = handle(c);
                    if (deep > 1) stable.put(h, deep - 1);
                    return h;
                }
                case HELD_ELEMENT: return reflection().readArrayElement((JavaConstant) handles.get((int) a), (int) b).asInt();
                // Of such a value (b 0) whether it is a number (1), null (2) or an object (3); (1) its bits.
                case HELD_FACT: {
                    JavaConstant c = (JavaConstant) handles.get((int) a);
                    if (b == 1) return ((PrimitiveConstant) c).getRawValue();
                    return c.getJavaKind() != JavaKind.Object ? 1 : c.isNull() ? 2 : 3;
                }
                // What a call by the method handle, or of the MemberName, b does: invokeBasic if a
                // is 1. Or -1.
                case TARGET: {
                    MethodHandleAccessProvider access = reflection().getMethodHandleAccess();
                    JavaConstant c = (JavaConstant) handles.get((int) b);
                    ResolvedJavaMethod m = a == 1 ? access.resolveInvokeBasicTarget(c, true) : access.resolveLinkToTarget(c);
                    return m == null ? -1 : handle(m);
                }
                // The method handle that a, a method handle, is but a counter around, until it was
                // called often enough to be worth inlining (MethodHandleImpl.CountingWrapper), or a.
                case WITHIN: {
                    JavaConstant c = (JavaConstant) handles.get((int) a);
                    for (;;) {
                        ResolvedJavaType t = runtime.getHostJVMCIBackend().getMetaAccess().lookupJavaType(c);
                        if (t == null || !t.getName().equals("Ljava/lang/invoke/MethodHandleImpl$CountingWrapper;")) break;
                        JavaConstant in = null;
                        for (jdk.vm.ci.meta.ResolvedJavaField f : t.getInstanceFields(false))
                            if (f.getName().equals("target")) in = reflection().readFieldValue(f, c);
                        if (in == null || in.isNull()) throw new IllegalStateException("a CountingWrapper without a target");
                        c = in;
                    }
                    return c.equals(handles.get((int) a)) ? a : handle(c);
                }
                // Where HotSpot has method a, for code that is gone if the method is.
                // Where in a class it says which method runs for a: how far into the class.
                // Whether an exception ever came out of the call at b of method a, or to it.
                case THREW: return method(a).getProfilingInfo().getExceptionSeen((int) b) == jdk.vm.ci.meta.TriState.TRUE ? 1 : 0;
                case VTABLE: return method(a).vtableEntryOffset(method(a).getDeclaringClass());
                case CODE_METHOD: {
                    named.add((HotSpotResolvedObjectType) method(a).getDeclaringClass());
                    return placeOf(method(a));
                }
                // The class of the object a.
                case TYPE_OF: return handle(runtime.getHostJVMCIBackend().getMetaAccess().lookupJavaType((JavaConstant) handles.get((int) a)));
                // The class that the object a, a java.lang.Class, is, if it has objects, or -1.
                case NAMED_TYPE: {
                    ResolvedJavaType t = reflection().asJavaType((JavaConstant) handles.get((int) a));
                    return t instanceof HotSpotResolvedObjectType ? handle(t) : -1;
                }
                // Whether type a is b or extends it.
                case EXTENDS: return ((ResolvedJavaType) handles.get((int) b)).isAssignableFrom((ResolvedJavaType) handles.get((int) a)) ? 1 : 0;
                case METHOD_FACT: switch ((int) b) {
                    case 0: return method(a).isConstructor() ? 1 : 0;
                    // The class it is of, as a reference.
                    case 1: return handle(reflection().asJavaClass(method(a).getDeclaringClass()));
                    default: throw new IllegalArgumentException("no fact " + b + " of a method");
                }
                default: throw new IllegalArgumentException("no question " + what);
            }
        }

        private static final java.lang.reflect.Method POINTER;
        static {
            try {
                POINTER = Class.forName("jdk.vm.ci.hotspot.HotSpotResolvedJavaMethodImpl").getDeclaredMethod("getMethodPointer");
                POINTER.setAccessible(true);
            } catch (ReflectiveOperationException e) {
                throw new ExceptionInInitializerError(e);
            }
        }
        static long placeOf(HotSpotResolvedJavaMethod m) {
            try {
                return (long) POINTER.invoke(m);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }

        ResolvedJavaType known(Class<?> c) { return runtime.getHostJVMCIBackend().getMetaAccess().lookupJavaType(c); }

        long bound(ResolvedJavaType t) {
            return !(t instanceof HotSpotResolvedObjectType) || t.isJavaLangObject() || t.getElementalType().isInterface() ? -1 : handle(t);
        }

        ConstantReflectionProvider reflection() { return runtime.getHostJVMCIBackend().getConstantReflection(); }

        /** Whether the final fields of a class's objects are never written again, as C2 has it
         *  (ciField, trust_final_non_static_fields). */
        boolean trusted(HotSpotResolvedObjectType t) {
            String n = t.getName();
            Class<?> c = runtime.getMirror(t);
            return n.startsWith("Ljava/lang/invoke/") || n.startsWith("Lsun/invoke/") || n.startsWith("Ljdk/internal/foreign/")
                || n.startsWith("Ljdk/internal/vm/vector/") || c.isRecord() || c.isHidden();
        }

        /** Whether a class is there as long as the VM is. */
        static boolean stays(Class<?> c) {
            while (c.isArray()) c = c.getComponentType();
            ClassLoader l = c.getClassLoader();
            return !c.isHidden() && (l == null || l == ClassLoader.getPlatformClassLoader() || l == ClassLoader.getSystemClassLoader());
        }

        /** Whether m is compiled of a LambdaForm, by its annotation (the VM's _compiledLambdaForm). */
        boolean form(HotSpotResolvedJavaMethod m) {
            Object id = config.getConstants().get("vmIntrinsics::_compiledLambdaForm");
            if (id == null) throw new IllegalStateException("the VM does not say how it tells the methods of LambdaForms");
            return m.intrinsicId() == ((Number) id).intValue();
        }

        /** The number of `o`, the same each time for the same. */
        long handle(Object o) {
            Integer i = numbers.putIfAbsent(o, handles.size());
            if (i != null) return i;
            handles.add(o);
            return handles.size() - 1;
        }

        public byte[] bytes(int what, long a) {
            for (;;) try { return bytesOnce(what, a); } catch (OutOfMemoryError e) { waitForRoom(); }
        }
        private byte[] bytesOnce(int what, long a) {
            switch (what) {
                case CODE: return method(a).getCode();
                case SIGNATURE: return method(a).getSignature().toMethodDescriptor().getBytes(StandardCharsets.UTF_8);
                case TYPE_NAME: return ((ResolvedJavaType) handles.get((int) a)).toJavaName().getBytes(StandardCharsets.UTF_8);
                case NAME: return method(a).format("%H.%n(%P)").getBytes(StandardCharsets.UTF_8);
                default: throw new IllegalArgumentException("no question " + what);
            }
        }

        /** A value of the VM's by its name; Long.MIN_VALUE if it has none of that name. */
        public long named(int what, byte[] name) {
            for (;;) try { return namedOnce(what, name); } catch (OutOfMemoryError e) { waitForRoom(); }
        }
        private long namedOnce(int what, byte[] name) {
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
                // Those the VM does not list for a compiler are numbers here, and it is asked for them.
                case FLAG: v = config.getFlags().containsKey(n) ? config.getFlags().get(n).value : new jdk.vm.ci.hotspot.HotSpotVMConfigAccess(config).getFlag(n, Integer.class, null); break;
                case DECLINE: reason = n; return 0;
                case RETRY: reason = n; retry = true; return 0;
                case PRINT: System.err.println(n); return 0;
                // Where an object has a field: class.name.
                case OFFSET: {
                    int dot = n.lastIndexOf('.');
                    try {
                        ResolvedJavaType t = runtime.getHostJVMCIBackend().getMetaAccess().lookupJavaType(Class.forName(n.substring(0, dot), false, null));
                        for (jdk.vm.ci.meta.ResolvedJavaField f : t.getInstanceFields(true)) if (f.getName().equals(n.substring(dot + 1))) return f.getOffset();
                    } catch (ClassNotFoundException e) { throw new IllegalArgumentException("no class for the field " + n, e); }
                    return Long.MIN_VALUE;
                }
                // The number the VM has for a method: class.name(arguments)result.
                case INTRINSIC:
                    for (jdk.vm.ci.hotspot.VMIntrinsicMethod m : config.getIntrinsics())
                        if (n.equals(m.declaringClass.replace('.', '/') + "." + m.name + m.descriptor)) return m.id;
                    return Long.MIN_VALUE;
                default: throw new IllegalArgumentException("no question " + what);
            }
            if (v == null) return Long.MIN_VALUE;
            if (v instanceof Boolean) return ((Boolean) v) ? 1 : 0;
            return ((Number) v).longValue();
        }

        // ---- what is installed -----------------------------------------------------------
        // In words (src/out.coil): the code's size, the frame's, where in it the deopt
        // rescue slot is (-1 for none), the data section's size, how many sites, how much of the code is before its traps; the
        // code and the data, eight bytes to a word; then sites, each a kind and its pc.
        // After the data, which references go in it: how many, then each its handle and where.
        static final int MARK = 1, DATA = 3, SAFEPOINT = 4, HANDLER = 5, CALL = 6;
        long[] w;
        int at;
        long next() { return w[at++]; }

        void install(long[] made) {
            w = made;
            at = 0;
            int codeSize = (int) next(), frameSize = (int) next(), rescue = (int) next(), dataSize = (int) next(), sites = (int) next(), running = (int) next();
            byte[] code = bytesOf(codeSize);
            byte[] data = bytesOf(dataSize);
            List<Site> all = new ArrayList<>();
            List<DataPatch> dataPatches = new ArrayList<>();
            for (int i = 0, n = (int) next(); i < n; i++) {
                VMConstant c = (VMConstant) handles.get((int) next());
                dataPatches.add(new DataPatch((int) next(), new ConstantReference(c)));
            }
            // A class named by its address alone may be unloaded, and another be put there: with
            // its object in the data, the code goes when it does.
            for (ResolvedJavaMethod x : inlined) named.add((HotSpotResolvedObjectType) x.getDeclaringClass());
            for (HotSpotResolvedObjectType t : named) {
                if (stays(runtime.getMirror(t))) continue;
                int place = (data.length + 7) / 8 * 8;
                data = java.util.Arrays.copyOf(data, place + 8);
                dataPatches.add(new DataPatch(place, new ConstantReference((VMConstant) reflection().asJavaClass(t))));
            }
            for (int i = 0; i < sites; i++) {
                int kind = (int) next(), pc = (int) next();
                switch (kind) {
                    case MARK: all.add(new Mark(pc, (int) next())); break;
                    // The method, by its handle, and whether the call goes straight to it.
                    case CALL: {
                        HotSpotResolvedJavaMethod callee = method(next());
                        boolean direct = next() != 0;
                        all.add(new Call(callee, pc, 4, direct, debugInfo()));
                        break;
                    }
                    case DATA: {
                        DataSectionReference ref = new DataSectionReference();
                        ref.setOffset((int) next());
                        all.add(new DataPatch(pc, ref));
                        break;
                    }
                    // Where an exception goes that comes out of the call that returns here.
                    case HANDLER: all.add(new jdk.vm.ci.code.site.ExceptionHandler(pc, (int) next())); break;
                    case SAFEPOINT: all.add(new Infopoint(pc, debugInfo(), InfopointReason.SAFEPOINT)); break;
                    default: throw new IllegalStateException("no site of kind " + kind);
                }
            }
            // HotSpot takes them by where they are, and a mark before what it is of.
            all.sort(java.util.Comparator.comparingInt(site -> site.pcOffset));
            HotSpotResolvedJavaMethod m = method(0);
            String dump = System.getProperty("stogir.dump");
            if (dump != null) {
                try {
                    java.nio.file.Files.write(java.nio.file.Path.of(dump, dumped(m, request.getEntryBCI()) + ".bin"), code);
                } catch (java.io.IOException e) {
                    throw new RuntimeException(e);
                }
            }
            List<ResolvedJavaMethod> methods = new ArrayList<>(List.of(m));
            for (ResolvedJavaMethod x : inlined) if (!x.equals(m)) methods.add(x);
            HotSpotCompiledNmethod nm = new HotSpotCompiledNmethod(m.format("%H.%n"), code, code.length, all.toArray(new Site[0]),
                assumptions.toArray(), methods.toArray(new ResolvedJavaMethod[0]), new HotSpotCompiledCode.Comment[0], data, 16,
                dataPatches.toArray(new DataPatch[0]), false, frameSize,
                rescue < 0 ? null : StackSlot.get(kindOf(JavaKind.Long), rescue, false), m, request.getEntryBCI(), request.getId(),
                request.getJvmciEnv(), false);
            jdk.vm.ci.code.InstalledCode there = runtime.getHostJVMCIBackend().getCodeCache().installCode(m, nm, null, guesses, true);
            // Not that of a loop: calls do not go there.
            if (request.getEntryBCI() < 0) sizes.put(m, running);
            if (dump != null) placed(dump, dumped(m, request.getEntryBCI()), there.getStart(), code.length);
        }

        /** How many bytes each method's own code is but for its traps, for as long as the class is there. */
        static final java.util.Map<HotSpotResolvedJavaMethod, Integer> sizes = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

        /** For tools/hot.py: where each method's code is, and its file. */
        /** What a method's code is called there: that entered in a loop is another than its own. */
        static String dumped(HotSpotResolvedJavaMethod m, int entry) {
            return m.format("%H.%n").replace('/', '.') + (entry < 0 ? "" : "@" + entry);
        }
        static synchronized void placed(String dump, String name, long start, int size) {
            try {
                java.nio.file.Files.writeString(java.nio.file.Path.of(dump, "placed.txt"),
                    start + " " + size + " " + name + "\n",
                    java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
            } catch (java.io.IOException e) {
                throw new RuntimeException(e);
            }
        }

        /**
         * Installs code that is no method's (its size and it, then where in it the VM may be
         * called from, or -1), whose frame is its caller's frame register and return address
         * and holds no reference. Where it is.
         */
        public long stub(long[] made) {
            for (;;) try { return stubOnce(made); } catch (OutOfMemoryError e) { waitForRoom(); }
        }
        private long stubOnce(long[] made) {
            w = made;
            at = 0;
            int size = (int) next(), pc = (int) next();
            byte[] code = bytesOf(size);
            Site[] sites = pc < 0 ? new Site[0] : new Site[] {new Infopoint(pc, new DebugInfo(null), InfopointReason.SAFEPOINT)};
            if (pc >= 0) ((Infopoint) sites[0]).debugInfo.setReferenceMap(new HotSpotReferenceMap(new Location[0], new Location[0], new int[0], 8));
            // HotSpot asks for a slot to save a pc in of any code with a map; a stub is never deoptimized.
            HotSpotCompiledCode c = new HotSpotCompiledCode("stogir stub", code, size, sites, new Assumptions.Assumption[0],
                new ResolvedJavaMethod[0], new HotSpotCompiledCode.Comment[0], new byte[0], 16, new DataPatch[0], false, 16,
                StackSlot.get(kindOf(JavaKind.Long), 0, false));
            return runtime.getHostJVMCIBackend().getCodeCache().installCode(null, c, null, null, true).getStart();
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
            // Objects that nobody made yet: HotSpot does if it goes on from here.
            unmade = new VirtualObject[(int) next()];
            int[] parts = new int[unmade.length];
            for (int i = 0; i < unmade.length; i++) {
                unmade[i] = VirtualObject.get((ResolvedJavaType) handles.get((int) next()), i, next() != 0);
                parts[i] = (int) next();
            }
            int frames = (int) next();
            BytecodeFrame frame = null;
            for (int f = 0; f < frames; f++) {
                HotSpotResolvedJavaMethod m = method(next());
                // During a call: what the call takes is off the stack, and it is not done again.
                boolean during = next() != 0;
                int bci = (int) next(), locals = (int) next(), stack = (int) next();
                JavaValue[] values = new JavaValue[locals + stack];
                JavaKind[] kinds = new JavaKind[locals + stack];
                for (int i = 0; i < values.length; i++) {
                    kinds[i] = JavaKind.values()[(int) next()];
                    values[i] = value(kinds[i]);
                }
                // The locks it holds: each its object, and where in the frame that object's header is.
                int held = (int) next();
                JavaValue[] all = java.util.Arrays.copyOf(values, values.length + held);
                for (int i = 0; i < held; i++) {
                    JavaValue owner = value(JavaKind.Object);
                    all[values.length + i] = new StackLockValue(owner, StackSlot.get(kindOf(JavaKind.Long), (int) next(), false), false);
                }
                frame = new BytecodeFrame(frame, m, bci, false, during, all, kinds, locals, stack, held);
            }
            for (int i = 0; i < unmade.length; i++) {
                JavaKind[] kinds = new JavaKind[parts[i]];
                JavaValue[] values = new JavaValue[parts[i]];
                for (int k = 0; k < kinds.length; k++) {
                    kinds[k] = JavaKind.values()[(int) next()];
                    values[k] = value(kinds[k]);
                }
                unmade[i].setValues(values, kinds);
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
            DebugInfo info = unmade.length == 0 ? new DebugInfo(frame) : new DebugInfo(frame, unmade);
            // Vectors may be held where a thread is stopped: told that registers are of 16 bytes,
            // HotSpot saves the whole of them there, and not only the halves that are doubles.
            info.setReferenceMap(new HotSpotReferenceMap(objects, new Location[refs], sizes, 16));
            return info;
        }

        // Where a value is: 0 nowhere, 1 a constant, 2 a register (JVMCI's number), 3 a stack
        // slot, so many bytes above sp.
        // 4 the one of those that nobody made yet.
        VirtualObject[] unmade;
        JavaValue value(JavaKind kind) {
            int where = (int) next();
            long x = next();
            switch (where) {
                case 0: return Value.ILLEGAL;
                case 4: return unmade[(int) x];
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
