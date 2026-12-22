import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.lang.ref.WeakReference;
import java.lang.reflect.Array;
import java.util.Arrays;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/** Methods the compiler does in place of a call: each on what is ordinary and what is not. */
public class Known {
    static final double[] DOUBLES = {0.0, -0.0, 1, -1, 2, 0.5, -0.5, 1.5, 2.5, -2.5, 1e300, 1e-300, Double.MIN_VALUE, Double.MAX_VALUE,
        Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NaN, 3.141592653589793, 4503599627370497.5, -1e18};
    static final int[] INTS = {0, 1, -1, 2, 7, 255, 256, -256, 65535, 65536, 0x12345678, 0x87654321, Integer.MAX_VALUE, Integer.MIN_VALUE};
    static final long[] LONGS = {0, 1, -1, 1L << 32, -(1L << 32), 0x123456789abcdefL, 0xfedcba9876543210L, Long.MAX_VALUE, Long.MIN_VALUE};

    static long mix(long h, long x) { return h * 1000003 + x; }
    static long mix(long h, double x) { return mix(h, x != x ? 77 : Double.doubleToRawLongBits(x)); }
    static long mix(long h, float x) { return mix(h, x != x ? 78 : (long) Float.floatToRawIntBits(x)); }

    static long one(long h, double x) {
        float y = (float) x;
        h = mix(h, Math.sqrt(x)); h = mix(h, StrictMath.sqrt(x)); h = mix(h, Math.abs(x)); h = mix(h, Math.abs(y));
        h = mix(h, Math.rint(x)); h = mix(h, Math.floor(x)); h = mix(h, Math.ceil(x));
        h = mix(h, Math.sin(x)); h = mix(h, Math.cos(x)); h = mix(h, Math.tan(x));
        h = mix(h, Math.exp(x)); h = mix(h, Math.log(x)); h = mix(h, Math.log10(x));
        h = mix(h, Double.longBitsToDouble(Double.doubleToRawLongBits(x) ^ 1)); h = mix(h, Float.intBitsToFloat(Float.floatToRawIntBits(y) ^ 1));
        return mix(h, Math.round(x));
    }
    static long two(long h, double x, double y) {
        float a = (float) x, b = (float) y;
        h = mix(h, Math.min(x, y)); h = mix(h, Math.max(x, y)); h = mix(h, Math.min(a, b)); h = mix(h, Math.max(a, b));
        h = mix(h, Math.fma(x, y, 0.1)); h = mix(h, Math.fma(a, b, 0.1f));
        return mix(h, Math.pow(x, y));
    }
    static long ints(long h, int x, int y) {
        h = mix(h, Math.min(x, y)); h = mix(h, Math.max(x, y)); h = mix(h, Math.abs(x));
        h = mix(h, Integer.numberOfLeadingZeros(x)); h = mix(h, Integer.numberOfTrailingZeros(x)); h = mix(h, Integer.bitCount(x));
        return mix(mix(h, Integer.reverse(x)), Integer.reverseBytes(x));
    }
    static long longs(long h, long x, long y) {
        h = mix(h, Math.min(x, y)); h = mix(h, Math.max(x, y)); h = mix(h, Math.abs(x)); h = mix(h, Math.multiplyHigh(x, y));
        h = mix(h, Math.unsignedMultiplyHigh(x, y));
        h = mix(h, Long.numberOfLeadingZeros(x)); h = mix(h, Long.numberOfTrailingZeros(x)); h = mix(h, Long.bitCount(x));
        return mix(mix(h, Long.reverse(x)), Long.reverseBytes(x));
    }

    // ---- arrays ----
    static String copy(Object from, int at, Object to, int there, int n) {
        try { System.arraycopy(from, at, to, there, n); return "copied"; }
        catch (RuntimeException e) { return e.getClass().getSimpleName() + ": " + e.getMessage(); }
    }
    static long arrays(long h, int round) {
        byte[] b = new byte[40]; short[] s = new short[40]; char[] c = new char[40]; int[] i = new int[40]; long[] l = new long[40];
        boolean[] z = new boolean[40]; float[] f = new float[40]; double[] d = new double[40]; String[] t = new String[40];
        for (int k = 0; k < 40; k++) {
            b[k] = (byte) (k * round); s[k] = (short) (k * round); c[k] = (char) (k * round); i[k] = k * round; l[k] = k * (long) round;
            z[k] = (k & round) != 0; f[k] = k + round; d[k] = k - round; t[k] = NAMES[(k + round) & 7];
        }
        int at = round % 7, to = (round >> 3) % 7, n = round % 30;
        System.arraycopy(b, at, b, to, n); System.arraycopy(s, at, s, to, n); System.arraycopy(c, at, c, to, n); System.arraycopy(i, at, i, to, n);
        System.arraycopy(l, at, l, to, n); System.arraycopy(z, at, z, to, n); System.arraycopy(f, at, f, to, n); System.arraycopy(d, at, d, to, n);
        System.arraycopy(t, at, t, to, n);
        h = mix(h, Arrays.hashCode(b.clone())); h = mix(h, Arrays.hashCode(s.clone())); h = mix(h, Arrays.hashCode(c.clone()));
        h = mix(h, Arrays.hashCode(i.clone())); h = mix(h, Arrays.hashCode(l.clone())); h = mix(h, Arrays.hashCode(z.clone()));
        h = mix(h, Arrays.hashCode(f.clone())); h = mix(h, Arrays.hashCode(d.clone())); h = mix(h, Arrays.hashCode(t.clone()));
        h = mix(h, new int[n].clone().length);
        Object[] made = (Object[]) Array.newInstance(round % 2 == 0 ? String.class : Object.class, n);
        h = mix(h, made.length + made.getClass().getName().hashCode());
        int[] more = (int[]) Array.newInstance(int.class, n);
        h = mix(h, more.length + Arrays.hashCode(more));
        return mix(h, Arrays.copyOf(t, 50, Object[].class).length + Arrays.asList(t).toArray(new String[0]).length);
    }
    static final String[] NAMES = {"a", "bb", "ccc", "d", "ee", "fff", "g", null};
    static long wrong(long h, int round) {
        Object[] mixed = {"x", "y", 3, "z"};
        String[] words = {"-", "-", "-", "-"};
        int[] ints = new int[4];
        String r;
        switch (round & 7) {
            case 0: r = copy(mixed, 0, words, 0, 4); break;              // two of them, then it throws
            case 1: r = copy(null, 0, words, 0, 1); break;
            case 2: r = copy(ints, 0, words, 0, 1); break;
            case 3: r = copy(words, 3, words, 0, 2); break;
            case 4: r = copy(words, -1, words, 0, 2); break;
            case 5: r = copy("no array", 0, words, 0, 1); break;
            case 6: r = copy(mixed, 0, words, 2, 2); break;
            default: r = copy(ints, 0, ints, 1, -1);
        }
        return mix(mix(h, r.hashCode()), Arrays.hashCode(words));
    }

    // ---- objects ----
    static class Plain implements Cloneable {
        int a = 5; Object o = "o"; byte b = 3;
        Plain copy() { try { return (Plain) clone(); } catch (CloneNotSupportedException e) { throw new AssertionError(e); } }
    }
    static final Object[] LENGTHS = {new int[3], new byte[5], new Object[2], new String[0][1], "none", null, new double[7], new boolean[1], 5, new long[9]};
    static final Class<?>[] KINDS = {int.class, void.class, int[].class, Object[].class, String.class, Runnable.class, String[][].class, boolean.class, Known.class};
    static int length(Object x) {
        try { return Array.getLength(x); } catch (IllegalArgumentException e) { return -e.getMessage().length(); } catch (NullPointerException e) { return -1; }
    }
    // Of many classes, some with a hashCode of their own, and some that have no hash yet or are locked.
    static final class Own { final int x; Own(int x) { this.x = x; } @Override public int hashCode() { return x * 7; } }
    static final class Next { } static class Other { } static final class Under extends Other { }
    static int hash(Object x) { return x == null ? 0 : x.hashCode(); }
    static final Object[] SEEN = {new Next(), new Other(), new Under(), new Object(), new int[2], "s", 5, new Own(3), 2.5, new Plain()};
    static int hashes(Object o, int round) {
        Object x = SEEN[round % SEEN.length];
        int first = hash(x), again = hash(x), wrong = 0;
        if (first != again) wrong++;
        if (!(x instanceof Own || x instanceof String || x instanceof Number) && first != System.identityHashCode(x)) wrong++;
        synchronized (x) { if (hash(x) != first) wrong++; }
        Object n = (round & 1) == 0 ? new Next() : new Under();
        System.identityHashCode(round % 3 == 0 ? n : x);
        if (hash(n) != System.identityHashCode(n)) wrong++;
        if (hash(new Own(round)) != round * 7) wrong++;
        if (wrong != 0) throw new AssertionError("hash of " + x.getClass() + " in round " + round);
        return hash(o);
    }
    static long objects(long h, Object o, int round) {
        h = mix(h, o.getClass().getName().hashCode());
        int hash = System.identityHashCode(o);
        Plain p = new Plain();
        int own = p.hashCode();
        boolean same = own == p.hashCode() && own == System.identityHashCode(p) && hash == System.identityHashCode(o);
        synchronized (p) { same &= own == p.hashCode(); }
        h = mix(h, same ? 1 : 0); h = mix(h, System.identityHashCode(null));
        Plain q = p.copy();
        h = mix(h, q.a + q.b + (q.o == p.o ? 1 : 0) + (q != p ? 1 : 0));
        h = mix(h, hashes(o, round) == o.hashCode() ? 1 : 0); h = mix(h, hashes(p, round) == own ? 1 : 0);
        h = mix(h, length(LENGTHS[round % LENGTHS.length])); h = mix(h, length(new Object[round & 15])); h = mix(h, length(o));
        for (Class<?> k : KINDS) h = mix(h, (k.isArray() ? 1 : 0) + (k.isPrimitive() ? 2 : 0));
        h = mix(h, (KINDS[round % KINDS.length].isArray() ? 1 : 0) + (int[].class.isArray() ? 2 : 0) + (int.class.isPrimitive() ? 4 : 0) + (Object.class.isArray() ? 8 : 0));
        Class<?> c = TYPES[round % TYPES.length];
        h = mix(h, c.isInstance(o) ? 1 : 0); h = mix(h, c.isInstance(null) ? 1 : 0);
        return mix(h, Thread.currentThread() == MAIN ? 1 : 0);
    }
    static final Class<?>[] TYPES = {Object.class, String.class, Comparable.class, int.class, Number.class, Object[].class};
    static final Object[] THINGS = {"s", 3, 4L, new Object[2], new int[1], new Known()};
    static final Thread MAIN = Thread.currentThread();

    // ---- memory, through what is made on Unsafe ----
    int x; long y; volatile Object z; boolean w; byte v; char u; short t; float g; double d;
    static final VarHandle X, Y, Z, W, V, U, T, G, D, ELEMENTS = MethodHandles.arrayElementVarHandle(Object[].class);
    static {
        try {
            MethodHandles.Lookup l = MethodHandles.lookup();
            X = l.findVarHandle(Known.class, "x", int.class); Y = l.findVarHandle(Known.class, "y", long.class);
            Z = l.findVarHandle(Known.class, "z", Object.class); W = l.findVarHandle(Known.class, "w", boolean.class);
            V = l.findVarHandle(Known.class, "v", byte.class); U = l.findVarHandle(Known.class, "u", char.class);
            T = l.findVarHandle(Known.class, "t", short.class); G = l.findVarHandle(Known.class, "g", float.class);
            D = l.findVarHandle(Known.class, "d", double.class);
        } catch (ReflectiveOperationException e) { throw new ExceptionInInitializerError(e); }
    }
    static final AtomicInteger COUNT = new AtomicInteger();
    static final AtomicLong BIG = new AtomicLong();
    static final AtomicReference<Object> LAST = new AtomicReference<>();
    static final Object[] SLOTS = new Object[64];
    static long memory(long h, Known k, int r) {
        X.setVolatile(k, r); h = mix(h, (int) X.getAcquire(k)); h = mix(h, X.compareAndSet(k, r, -r) ? 1 : 0); h = mix(h, X.compareAndSet(k, r + 1, 5) ? 1 : 0);
        h = mix(h, (int) X.compareAndExchange(k, -r, r)); h = mix(h, (int) X.getAndAdd(k, 3)); h = mix(h, k.x);
        Y.setRelease(k, (long) r << 33); h = mix(h, (long) Y.getVolatile(k)); h = mix(h, Y.compareAndSet(k, (long) r << 33, -7L) ? 1 : 0); h = mix(h, k.y);
        W.setVolatile(k, (r & 1) == 1); h = mix(h, (boolean) W.getVolatile(k) ? 1 : 0); V.setVolatile(k, (byte) r); h = mix(h, (byte) V.getVolatile(k));
        U.setVolatile(k, (char) r); h = mix(h, (char) U.getVolatile(k)); T.setVolatile(k, (short) -r); h = mix(h, (short) T.getVolatile(k));
        G.setVolatile(k, r * 0.5f); h = mix(h, (float) G.getVolatile(k)); D.setVolatile(k, r * 0.25); h = mix(h, (double) D.getVolatile(k));
        Object[] box = {r};
        Z.setVolatile(k, box); h = mix(h, Z.compareAndSet(k, null, "no") ? 1 : 0); h = mix(h, Z.compareAndSet(k, box, "yes" + (r & 15)) ? 1 : 0);
        h = mix(h, Z.getVolatile(k).hashCode()); h = mix(h, Z.getAndSet(k, null).hashCode());
        ELEMENTS.setVolatile(SLOTS, r & 63, "e" + (r & 7)); h = mix(h, ELEMENTS.getVolatile(SLOTS, (r * 7) & 63) == null ? 0 : 1);
        h = mix(h, COUNT.incrementAndGet()); h = mix(h, BIG.addAndGet(r)); LAST.set(box); h = mix(h, LAST.getAndSet(k) == box ? 1 : 0);
        VarHandle.fullFence(); VarHandle.storeStoreFence(); Thread.onSpinWait();
        return h;
    }
    static long map(int n) {
        ConcurrentHashMap<Integer, Object> m = new ConcurrentHashMap<>();
        long h = 0;
        for (int i = 0; i < n; i++) { m.put(i % 5000, new int[] {i}); if (i % 3 == 0) m.remove(i / 2 % 5000); }
        for (Object o : m.values()) h += ((int[]) o)[0];
        return mix(h, m.size());
    }

    // What a weak reference gave is kept, whatever is collected meanwhile.
    static long weak(int n) {
        long bad = 0, alive = 0;
        WeakReference<?>[] refs = new WeakReference<?>[256];
        Object[] held = new Object[64];
        for (int i = 0; i < n; i++) {
            int[] a = new int[20 + i % 50];
            a[3] = i;
            refs[i & 255] = new WeakReference<>(a);
            WeakReference<?> r = refs[(i * 31) & 255];
            if (r != null) {
                int[] got = (int[]) r.get();
                if (got != null) { held[i & 63] = got; if (got.length != 20 + got[3] % 50) bad++; else alive++; }
            }
            int[] old = (int[]) held[(i * 7) & 63];
            if (old != null && old.length != 20 + old[3] % 50) bad++;
        }
        return alive == 0 ? -1 : bad;
    }

    public static void main(String[] args) {
        int n = Integer.parseInt(args[0]);
        long a = 0, b = 0, c = 0, d = 0, e = 0, f = 0;
        Known k = new Known();
        for (int r = 0; r < n; r++) {
            a = one(a, DOUBLES[r % DOUBLES.length] * (1 + r / 1000)); a = two(a, DOUBLES[r % DOUBLES.length], DOUBLES[(r / 20) % DOUBLES.length]);
            b = ints(b, INTS[r % INTS.length], INTS[(r / 14) % INTS.length]); b = longs(b, LONGS[r % LONGS.length], LONGS[(r / 9) % LONGS.length]);
            c = arrays(c, r); d = wrong(d, r);
            e = objects(e, THINGS[r % THINGS.length], r); f = memory(f, k, r);
        }
        System.out.println("floats " + a + "\nwords " + b + "\narrays " + c + "\nwrong " + d + "\nobjects " + e + "\nmemory " + f);
        System.out.println("map " + map(n * 10) + "\nweak " + weak(n * 100));
        long now = System.nanoTime(), then = System.currentTimeMillis();
        System.out.println("time " + (System.nanoTime() >= now && System.currentTimeMillis() >= then));
    }
}
