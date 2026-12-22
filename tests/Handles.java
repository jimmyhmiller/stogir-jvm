import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.invoke.VarHandle;
import java.util.function.IntBinaryOperator;
import java.util.function.IntFunction;
import java.util.function.Supplier;
import java.util.stream.IntStream;

/** Method handles, lambdas, joined strings, more arguments than there are registers, and remainders of floats. */
public class Handles {
    int field; static int[] array = new int[16];
    static final MethodHandle ADD, OWN, MANY, GET, DROP; static final VarHandle FIELD, ELEMENT;
    static MethodHandle changing;
    static final java.lang.invoke.MutableCallSite SITE; static final MethodHandle AT_SITE, EITHER, SHOWN, SAFE;
    static {
        try {
            MethodHandles.Lookup l = MethodHandles.lookup();
            ADD = l.findStatic(Handles.class, "add", MethodType.methodType(int.class, int.class, int.class));
            OWN = l.findVirtual(Handles.class, "own", MethodType.methodType(long.class, long.class));
            MANY = l.findStatic(Handles.class, "many", MethodType.methodType(double.class, int.class, long.class, float.class, double.class,
                Object.class, short.class, byte.class, int.class, int.class, long.class, int.class, Object.class, int.class));
            GET = l.findGetter(Handles.class, "field", int.class);
            DROP = MethodHandles.dropArguments(MethodHandles.insertArguments(ADD, 1, 5), 0, String.class);
            FIELD = l.findVarHandle(Handles.class, "field", int.class);
            SITE = new java.lang.invoke.MutableCallSite(ADD);
            AT_SITE = SITE.dynamicInvoker();
            EITHER = MethodHandles.guardWithTest(l.findStatic(Handles.class, "odd", MethodType.methodType(boolean.class, int.class)),
                ADD, MethodHandles.permuteArguments(ADD, ADD.type(), 1, 0));
            SHOWN = l.findVirtual(Object.class, "toString", MethodType.methodType(String.class));
            SAFE = MethodHandles.catchException(l.findStatic(Handles.class, "over", MethodType.methodType(int.class, int.class)), ArithmeticException.class,
                MethodHandles.dropArguments(MethodHandles.constant(int.class, -7), 0, ArithmeticException.class));
            ELEMENT = MethodHandles.arrayElementVarHandle(int[].class);
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }
    static int add(int a, int b) { return a * 3 + b; }
    static boolean odd(int a) { return (a & 1) != 0; }
    static int over(int a) { return 100 / (a % 5); }
    @Override public String toString() { return "h" + field; }
    static final class Pair { final Object a; final int b; Pair(Object a, int b) { this.a = a; this.b = b; } @Override public String toString() { return a + ":" + b; } }
    /** Handles that never change, of methods that do: a call site's, a receiver's class, none at all. */
    static long fixed(Handles h, int i) throws Throwable {
        long r = (int) AT_SITE.invokeExact(i, 3) + 5L * (int) EITHER.invokeExact(i, 11) + (int) SAFE.invokeExact(i);
        Object o = i % 3 == 0 ? h : i % 3 == 1 ? (Object) "text" : new Pair(h, i);
        r = r * 31 + ((String) SHOWN.invokeExact(o)).hashCode();
        try { r += (long) OWN.invokeExact(i % 500 == 0 ? null : h, (long) i); } catch (NullPointerException e) { r ^= 77; }
        java.util.function.BiFunction<Object, Integer, Pair> make = Pair::new;
        Supplier<Object> later = () -> make.apply(o, i);
        return r * 31 + later.get().toString().hashCode();
    }
    long own(long x) { return x + field; }
    static double many(int a, long b, float c, double d, Object e, short f, byte g, int h, int i, long j, int k, Object l, int m) {
        return a + 2 * b + 3 * c + 4 * d + (e == null ? 5 : 7) + 6 * f + 7 * g + 8 * h + 9 * i + 10 * j + 11 * k + (l instanceof int[] ? ((int[]) l)[0] : 13) + m;
    }
    static double floats(float a, double b, float c, double d, float e, double f, float g, double h, float i, double j, int k, float l) {
        return a - 2 * b + 3 * c - 4 * d + 5 * e - 6 * f + 7 * g - 8 * h + 9 * i - 10 * j + 11 * k - 12 * l;
    }
    /** What came on the stack is wanted after a collection. */
    static int late(Object a, Object b, Object c, Object d, Object e, Object f, Object g, Object h, Object i, Object j) {
        int n = new int[300].length + size(100);
        return n + ((int[]) i)[0] + ((int[]) j)[0] + ((int[]) a)[0] + ((int[]) h)[0];
    }
    static int size(int n) { return new long[n].length; }

    static long handles(Handles h, int i) throws Throwable {
        long r = (int) ADD.invokeExact(i, 7);
        r += (long) OWN.invokeExact(h, (long) i);
        r += (int) GET.invokeExact(h) + (int) DROP.invokeExact("no", i);
        r += (long) (Long) OWN.invoke(h, i);
        r += (int) changing.invokeExact(i, i);
        r += Double.doubleToLongBits((double) MANY.invokeExact(i, 2L, 3f, 4.0, (Object) h, (short) 5, (byte) 6, i, 8, 9L, 10, (Object) array, 12));
        FIELD.setVolatile(h, i);
        if (FIELD.compareAndSet(h, i, i + 1)) r += (int) FIELD.getAndAdd(h, 3);
        return r + (int) ELEMENT.getAcquire(array, i & 15);
    }
    static int lambdas(int i) {
        int[] box = {i};
        IntBinaryOperator f = (a, b) -> a * b + box[0];
        Supplier<String> s = () -> "s" + i;
        IntFunction<int[]> make = int[]::new;
        return f.applyAsInt(i, 3) + s.get().hashCode() + make.apply(i & 31).length + IntStream.range(0, 10).map(x -> x * i).filter(x -> (x & 1) == 0).sum();
    }
    static String joined(int i, long l, double d, Object o, char c) { return "a" + i + ", " + l + c + d + o + "!"; }
    static float rest(float a, float b) { return a % b; }
    static double rest(double a, double b) { return a % b; }
    static boolean nothing(MethodHandle h, int i) throws Throwable {
        try { return (int) h.invokeExact(i, i) == -1; } catch (NullPointerException e) { return true; } catch (java.lang.invoke.WrongMethodTypeException e) { return false; }
    }

    public static void main(String[] args) throws Throwable {
        int rounds = Integer.parseInt(args[0]);
        long h = 0;
        Handles one = new Handles();
        for (int i = 0; i < rounds; i++) {
            if (i % 1000 == 0) changing = i % 2000 == 0 ? ADD : MethodHandles.permuteArguments(ADD, ADD.type(), 1, 0);
            if (i % 7000 == 6999) SITE.setTarget(i % 14000 == 6999 ? MethodHandles.permuteArguments(ADD, ADD.type(), 1, 0) : ADD);
            array[i & 15] = i;
            h = h * 31 + fixed(one, i);
            h = h * 31 + handles(one, i) + one.field;
            h = h * 31 + lambdas(i) + joined(i, i * 3L, i * 0.5, "o", 'c').hashCode();
            h = h * 31 + Double.doubleToLongBits(many(i, i + 1, i + 2, i + 3, null, (short) i, (byte) i, i + 4, i + 5, i + 6, i + 7, array, i + 8));
            h = h * 31 + Double.doubleToLongBits(floats(i, i + 1, i + 2, i + 3, i + 4, i + 5, i + 6, i + 7, i + 8.5f, i + 9.25, i + 10, i + 11.5f));
            Object x = new int[]{i};
            h = h * 31 + late(x, x, x, x, x, x, x, new int[]{i + 1}, new int[]{i + 2}, new int[]{i + 3});
            h = h * 31 + Float.floatToIntBits(rest(i * 1.5f, 7.25f)) + Double.doubleToLongBits(rest(-i * 2.5, 0.75)) + (rest(i, 0.0) == 0 ? 1 : 0);
            if (nothing(i % 777 == 0 ? null : i % 555 == 0 ? OWN : ADD, i)) h++;
        }
        System.out.println("hash " + h);
    }
}
