/**
 * Exceptions caught where they are thrown, in what called that, and further out; by one of many
 * handlers, by all of them in turn, with locks held, round loops, and by nothing. Each prints
 * what it worked out over many rounds, the first interpreted and the last compiled.
 */
public class Throws {
    static class Odd extends RuntimeException { final int n; Odd(int n) { super(null, null, false, false); this.n = n; } }
    static class Even extends Odd { Even(int n) { super(n); } }
    static class Seldom extends RuntimeException { final int n; Seldom(int n) { this.n = n; } }
    static class Never extends RuntimeException { }
    static final Odd ONE = new Odd(7);
    static int[] junk;

    static int odd(int i) { if ((i & 1) == 1) throw new Odd(i); return i; }
    static int either(int i) { if (i % 3 == 0) throw new Even(i); if (i % 3 == 1) throw new Odd(i); return i; }
    static int seldom(int i) { if (i % 1009 == 0) throw new Seldom(i); return i; }
    // Not inlined, as it calls itself.
    static int deep(int i, int n) { if (n == 0) return either(i); return deep(i, n - 1) + 1; }

    static int here(int i) {
        try { if (i % 5 == 0) throw new Odd(i); return i; } catch (Odd e) { return e.n * 3; }
    }
    static int inCaller(int i) { try { return odd(i); } catch (Odd e) { return -e.n; } }
    static int outOfCall(int i) { int k = i * 2; try { k = deep(i, 3); k++; } catch (Even e) { return k + e.n; } catch (Odd e) { return k - e.n; } return k; }
    static int wrongOnes(int i) {
        try { return deep(i, 2); }
        catch (Never e) { return 1; }
        catch (IllegalStateException e) { return 2; }
        catch (RuntimeException e) { return e instanceof Even ? 3 : 4; }
    }
    static int nested(int i) {
        int r = 0;
        try {
            try { r = deep(i, 1); } catch (Even e) { r += 10; throw new Odd(r + e.n); } finally { r += 100; }
        } catch (Odd e) { r += e.n; }
        return r;
    }
    static int again(int i) { try { return deep(i, 1); } catch (Odd e) { if (e instanceof Even) throw e; return 5; } }
    static int twice(int i) { try { return again(i); } catch (Odd e) { return e.n + 1; } }
    static int same(int i) { try { if (i % 7 == 0) throw ONE; return i; } catch (Odd e) { return e == ONE ? e.n : 0; } }
    static int rare(int i) { try { return seldom(i); } catch (Seldom e) { return e.n + e.getStackTrace().length * 0 + 9; } }

    int held;
    synchronized int locked(int i) { held++; return deep(i, 1); }
    synchronized int lockedTwice(int i) { held++; try { return locked(i); } finally { held--; } }
    int lockedHere(Object a, int i) {
        synchronized (a) { held++; synchronized (this) { return deep(i, 1); } }
    }
    static int locks(Throws t, Object a, int i) {
        int r = 0;
        try { r += t.locked(i); } catch (Odd e) { r += e.n; }
        try { r += t.lockedTwice(i); } catch (Even e) { r += 2; } catch (Odd e) { r += 3; }
        try { r += t.lockedHere(a, i); } catch (Odd e) { r -= e.n; }
        if (Thread.holdsLock(t) || Thread.holdsLock(a)) throw new Error("a lock is held");
        return r;
    }

    // Round a loop: on, out, and to its beginning; with what changes every round.
    static long loop(int n) {
        long s = 0; double d = 1; int caught = 0;
        for (int i = 0; i < n; i++) {
            try { s += either(i); d += 0.5; }
            catch (Even e) { caught++; s ^= e.n; continue; }
            catch (Odd e) { caught += 2; if (e.n == n - 1) break; }
            finally { s++; }
            s += caught;
        }
        return s + (long) d;
    }
    static long loopOfCalls(int n) {
        long s = 0; int i = 0;
        while (true) {
            try { while (i < n) { s += deep(i, 1); i++; } return s; }
            catch (Odd e) { s += 3; i += 1; }
        }
    }
    // Objects that never leave, wanted where it is caught.
    static class Pair { int a, b; Pair(int a, int b) { this.a = a; this.b = b; } }
    static int kept(int i) {
        Pair p = new Pair(i, 2);
        Integer boxed = i + 1000;
        try { p.b = deep(i, 1); p.a++; } catch (Odd e) { p.a += e.n; }
        return p.a * 3 + p.b + boxed;
    }
    static int collected(int i) {
        String s = "x" + (i & 3);
        try { junk = new int[300]; if (i % 4 == 0) { Odd e = new Odd(i); junk = new int[3000]; throw e; } return deep(i, 1) + s.length(); }
        catch (Odd e) { junk = new int[500]; return e.n + s.charAt(1); }
    }
    static int implied(int[] a, Object o, int i) {
        int r = 0;
        try { r += a[i % 11]; } catch (ArrayIndexOutOfBoundsException e) { r += 1000; }
        try { r += ((String) o).length(); } catch (ClassCastException e) { r += 100; } catch (NullPointerException e) { r += 200; }
        try { r += 10 / (i % 13); } catch (ArithmeticException e) { r += 300; }
        try { r += new int[i % 17 - 1].length; } catch (NegativeArraySizeException e) { r += 400; }
        return r;
    }
    static int depth;
    static int endless(int i) { depth++; return endless(i + 1) + 1; }
    static int overflows() { depth = 0; try { return endless(0); } catch (StackOverflowError e) { return depth > 500 ? 1 : 0; } }
    static int cleanly(int i) { int[] n = new int[1]; try { return deep(i, 1); } catch (Odd e) { n[0] = 1; } finally { n[0] += 2; junk = n; } return n[0]; }
    // A class that only its handler names, first there when the handler is first come to.
    static class Late extends RuntimeException { static { System.out.println("Late is there"); } Late() { } }
    static int late(int i, boolean really) { try { return deep(really ? 3 : 2, 1) + i; } catch (Late e) { return 1; } catch (Odd e) { return really ? 2 : 3; } }
    interface Task { int run(int i); }
    static int task(Task t, int i) { try { return t.run(i); } catch (Odd e) { return e.n * 2; } }

    static void say(String what, long x) { System.out.println(what + " " + x); }

    public static void main(String[] args) {
        int n = 60000;
        long[] s = new long[24];
        Throws t = new Throws(); Object a = new Object();
        int[] eight = {1, 2, 3, 4, 5, 6, 7, 8};
        Object[] kinds = {"four", 4, null};
        Task[] tasks = {i -> odd(i), i -> deep(i, 1), Throws::same};
        for (int i = 0; i < n; i++) {
            s[0] += here(i); s[1] += inCaller(i); s[2] += outOfCall(i); s[3] += wrongOnes(i); s[4] += nested(i); s[5] += twice(i);
            s[6] += same(i); s[7] += rare(i); s[8] += locks(t, a, i); s[9] += kept(i); s[10] += collected(i);
            if (i % 8 == 0) s[11] += implied(eight, kinds[i / 8 % 3], i);
            s[12] += cleanly(i); s[13] += late(i, false); s[14] += task(tasks[i % 3], i);
        }
        for (int i = 0; i < 30; i++) { s[15] += loop(20000 + i); s[16] += loopOfCalls(20000 + i); }
        for (int i = 0; i < 20; i++) s[17] += overflows();
        for (int i = 0; i < 20000; i++) s[18] += late(i, true);
        String[] names = {"here", "inCaller", "outOfCall", "wrongOnes", "nested", "twice", "same", "rare", "locks", "kept", "collected", "implied",
            "cleanly", "late", "tasks", "loop", "loopOfCalls", "overflows", "lateReally"};
        for (int k = 0; k < names.length; k++) say(names[k], s[k]);
        say("held", t.held);
        Thread w = new Thread(() -> { for (int i = 1; ; i++) deep(i * 3 + 2 - (i == 30000 ? 1 : 0), 2); });
        w.setUncaughtExceptionHandler((x, e) -> System.out.println("out of the thread: " + e.getClass().getName() + " " + ((Odd) e).n));
        w.start();
        try { w.join(); } catch (InterruptedException e) { throw new Error(e); }
    }
}
