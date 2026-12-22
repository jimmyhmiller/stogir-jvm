import java.lang.invoke.*;
import java.util.concurrent.atomic.*;

/** Numbers in memory updated at once: each against the same done plainly, and by many threads. */
public class Atomics {
    static final VarHandle INT, LONG, INTS = MethodHandles.arrayElementVarHandle(int[].class);
    static { try { INT = MethodHandles.lookup().findVarHandle(Atomics.class, "i", int.class); LONG = MethodHandles.lookup().findVarHandle(Atomics.class, "l", long.class); } catch (Exception e) { throw new Error(e); } }
    volatile int i; volatile long l;
    static void same(String what, long is, long should) { if (is != should) throw new AssertionError(what + ": " + is + ", not " + should); }

    static void round(Atomics a, int[] some, int r) {
        int x = a.i, d = r * 0x9E3779B9; long y = a.l, e = d * 0x100000003L;
        switch (r % 5) {
            case 0: same("add", (int) INT.getAndAdd(a, d), x); same("added", a.i, x + d); same("add", (long) LONG.getAndAdd(a, e), y); same("added", a.l, y + e); break;
            case 1: same("and", (int) INT.getAndBitwiseAnd(a, d | 0xffff), x); same("anded", a.i, x & (d | 0xffff)); same("and", (long) LONG.getAndBitwiseAnd(a, e | 0xffffffffL), y); same("anded", a.l, y & (e | 0xffffffffL)); break;
            case 2: same("or", (int) INT.getAndBitwiseOr(a, d & 0x80f0f0f0), x); same("ored", a.i, x | (d & 0x80f0f0f0)); same("or", (long) LONG.getAndBitwiseOr(a, e & 0x8000f0f0f0f0L), y); same("ored", a.l, y | (e & 0x8000f0f0f0f0L)); break;
            case 3: same("xor", (int) INT.getAndBitwiseXor(a, d), x); same("xored", a.i, x ^ d); same("xor", (long) LONG.getAndBitwiseXor(a, e), y); same("xored", a.l, y ^ e); break;
            default: same("set", (int) INT.getAndSet(a, d), x); same("set to", a.i, d); same("set", (long) LONG.getAndSet(a, e), y); same("set to", a.l, e);
        }
        int k = r & 7, left = some[(k + 7) & 7], right = some[(k + 1) & 7], was = some[k];
        same("element", (int) INTS.getAndAdd(some, k, d), was); same("element after", some[k], was + d); same("left", some[(k + 7) & 7], left); same("right", some[(k + 1) & 7], right);
    }

    public static void main(String[] args) throws Exception {
        int n = Integer.parseInt(args[0]); Atomics a = new Atomics(); int[] some = new int[8];
        for (int r = 0; r < n; r++) round(a, some, r);
        System.out.println(a.i + " " + a.l + " " + java.util.Arrays.toString(some));
        AtomicInteger in = new AtomicInteger(Integer.MAX_VALUE - 5); AtomicLong lo = new AtomicLong(); LongAdder adder = new LongAdder(); AtomicLong turns = new AtomicLong();
        Thread[] ts = new Thread[6];
        for (int t = 0; t < ts.length; t++) { ts[t] = new Thread(() -> { for (int r = 0; r < n; r++) { in.incrementAndGet(); lo.addAndGet(-r); adder.add(r); turns.getAndAdd(in.getAndDecrement() == 0 ? 0 : 1); in.getAndIncrement(); } }); ts[t].start(); }
        for (Thread t : ts) t.join();
        System.out.println(in + " " + lo + " " + adder + " " + (turns.get() > 0));
        in.set(Integer.MAX_VALUE); System.out.println(in.incrementAndGet() + " " + in.getAndIncrement() + " " + in.decrementAndGet());
    }
}
