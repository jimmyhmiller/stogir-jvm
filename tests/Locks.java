/**
 * Locks, and loops entered from the interpreter: monitors nested, taken again, fought over,
 * waited on and left by an exception; loops with locals of every kind, entered while locks
 * are held. Each prints what it worked out, which does not depend on who won.
 */
public class Locks {
    static int count, inner;
    int mine;
    static final Object A = new Object(), B = new Object();

    static synchronized void up() { count++; }
    synchronized int own(int x) { mine += x; return mine; }
    synchronized int again(int x) { return own(x) + own(-x); }
    static int nested(int i) {
        synchronized (A) { synchronized (B) { synchronized (A) { inner += i & 1; } } }
        return i;
    }
    static synchronized int fails(int i) { if (i % 31 == 0) throw new IllegalStateException(); return i; }
    static int leaves(int i, Object o) {
        synchronized (o) {
            if (i % 17 == 0) return -i;
            return fails(i) + 1;
        }
    }
    static int collected(int i) {
        Object o = new int[]{i};
        synchronized (o) { int[] junk = new int[200]; synchronized (junk) { return ((int[]) o)[0] + junk[i % 200]; } }
    }

    static long kinds(int n, Object o, boolean z) {
        byte b = 1; char c = 2; short s = 3; float f = 0.5f; double d = 0.25; long l = 1; Object p = null; int dead = n * 3;
        l += dead;
        for (int i = 0; i < n; i++) {
            b += i; c += b; s ^= c; f = f * 0.5f + i; d = d * 0.5 + f; l = l * 31 + s;
            if ((i & 1023) == 0) p = new int[]{i, s};
            if (z) l++;
        }
        return l + b + c + s + (long) f + (long) d + ((int[]) p)[0] + o.hashCode();
    }
    static long nestedLoops(int n) {
        long h = 0;
        for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) h = h * 31 + (i ^ j);
        return h;
    }
    static long heldLoop(int n, Object o, Object q) {
        long h = 0;
        synchronized (o) {
            synchronized (q) {
                for (int i = 0; i < n; i++) { h = h * 31 + i; if ((i & 4095) == 0) h += new int[100].length; }
            }
            h++;
        }
        if (Thread.holdsLock(o) || Thread.holdsLock(q)) throw new AssertionError("a lock was kept");
        return h;
    }
    synchronized long ownLoop(int n) {
        long h = mine;
        for (int i = 0; i < n; i++) { h = h * 17 + i; mine ^= i; }
        return h;
    }
    static synchronized long classLoop(int n) { long h = 0; for (int i = 0; i < n; i++) h += i * h + 1; return h; }
    static long thrownFrom(int n, int[] a) {
        long h = 0;
        synchronized (a) { for (int i = 0; i < n; i++) h = h * 3 + a[i & 1023]; }
        return h;
    }

    static void free(Object o, int i) { if (Thread.holdsLock(o)) throw new AssertionError(i + ": the lock of " + o.getClass() + " was kept"); }

    public static void main(String[] args) throws Exception {
        int rounds = Integer.parseInt(args[0]);
        long h = 0;
        Object o = "a name";
        h = h * 31 + kinds(3_000_000, o, true);
        h = h * 31 + nestedLoops(1500);
        h = h * 31 + heldLoop(2_000_000, A, B);
        h = h * 31 + new Locks().ownLoop(2_000_000);
        h = h * 31 + classLoop(2_000_000);
        h = h * 31 + thrownFrom(2_000_000, new int[1024]);
        try { thrownFrom(2_000_000, new int[1000]); h++; } catch (ArrayIndexOutOfBoundsException e) { h += 7; }
        Locks one = new Locks();
        for (int i = 1; i < rounds; i++) {
            up();
            h = h * 31 + one.own(i) + one.again(i) + nested(i) + collected(i);
            try { h += leaves(i, one); } catch (IllegalStateException e) { h ^= i; }
            free(one, i); free(Locks.class, i); free(A, i); free(B, i);
        }
        int before = count, inside = inner;
        Thread[] all = new Thread[4];
        for (int t = 0; t < all.length; t++) {
            all[t] = new Thread(() -> { for (int i = 0; i < rounds; i++) { up(); nested(i); one.own(1); } });
            all[t].start();
        }
        for (Thread t : all) t.join();
        System.out.println("hash " + h + " count " + (count - before) + " " + (inner - inside) + " of " + one.mine);
    }
}
