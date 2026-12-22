/** Objects that nothing but the code that makes them sees, and those that something sees in the end. */
public class Spared {
    static class All {
        boolean z; byte b; short s; char c; int i; long j; float f; double d; Object o;
        All(int x) { z = (x & 1) != 0; b = (byte) x; s = (short) x; c = (char) x; i = x; j = (long) x << 33; f = x * 0.5f; d = x * 0.25; o = this.getClass() == All.class ? "o" : null; }
        long sum() { return (z ? 1 : 0) + b * 3L + s * 5L + c * 7L + i * 11L + j + (long) (f * 2) + (long) (d * 4) + (o == null ? 0 : o.hashCode()); }
        public String toString() { return z + " " + b + " " + s + " " + (int) c + " " + i + " " + j + " " + f + " " + d + " " + o; }
    }
    static class Pair { final Object a, b; Pair(Object a, Object b) { this.a = a; this.b = b; } }
    static final class Index { final String name; final int at; Index(String name) { this.name = name; at = 0; } Index(int at) { name = null; this.at = at; } }
    static class Cell { int n; Cell next; Cell(int n, Cell next) { this.n = n; this.next = next; } }
    static class Range { int at; final int end; Range(int end) { this.end = end; } boolean more() { return at < end; } int next() { return at++; } }

    static Object kept;
    static Object[] many = new Object[64];
    static int calls;

    static long kinds(int x) { return new All(x).sum(); }
    static Index index(Object key) {
        if (key instanceof Integer) return new Index((Integer) key);
        return new Index(key.toString());
    }
    static int find(int[] in, Object key) { Index i = index(key); return i.name != null ? i.name.length() : in[i.at]; }

    // What is not reached until late: the interpreter goes on with an object made only then.
    static String late(int x, int odd) {
        All a = new All(x);
        Pair p = new Pair(a, new Pair("in " + (x & 7), a));
        a.i += 5;
        if (x == odd) { Pair q = (Pair) p.b; return a + " " + (p.a == a) + " " + (q.b == a) + " " + q.a; }
        return null;
    }
    static int divided(int x, int by) {
        Cell c = new Cell(x, new Cell(x + 1, null));
        try { c.n = c.next.n / by; } catch (ArithmeticException e) { return c.n * 1000 + c.next.n; }
        return c.n;
    }
    // Something is collected, and moved, while only variables have the fields.
    static Object garbage(int x) { Object[] g = new Object[200]; g[x % 200] = g; many[x & 63] = g; if (++calls % 5000 == 0) System.gc(); return g[x % 200]; }
    static boolean across(int x) {
        byte[] bytes = new byte[8]; bytes[3] = (byte) x;
        Pair p = new Pair(bytes, "s" + x);
        garbage(x);
        return ((byte[]) p.a)[3] == (byte) x && p.b.equals("s" + x);
    }
    static int loop(int n) {
        int sum = 0;
        for (Range r = new Range(n); r.more();) sum = sum * 3 + r.next();
        return sum;
    }
    static int chain(int n) { Cell c = null; for (int i = 0; i < n; i++) c = new Cell(i, c); int s = 0; for (; c != null; c = c.next) s = s * 7 + c.n; return s; }
    static long previous(int n) { Cell last = new Cell(-1, null); long s = 0; for (int i = 0; i < n; i++) { Cell c = new Cell(i, null); s = s * 5 + last.n + (last == c ? 1000 : 0); last = c; } return s; }
    static int perhaps(int x) { Cell c = (x & 3) == 0 ? null : new Cell(x, null); return c == null ? -1 : c.n; }
    static void seen(int x) { Pair p = new Pair(x, "p"); if (x % 9999 == 9998) kept = p; }
    static int locked(int x) { Cell c = new Cell(x, null); synchronized (c) { c.n++; } return c.n; }
    static int asked(int x) {
        Object p = new Pair(x, x), c = new Cell(x, null);
        return (p instanceof Pair ? 1 : 0) + (p instanceof Cell ? 2 : 0) + (c == p ? 4 : 0) + (c != null ? 8 : 0) + (p.getClass() == Pair.class ? 16 : 0) + ((Cell) c).n;
    }
    static int small(int x) { All a = new All(x); a.b = (byte) (x * 3); a.c = (char) (x * 40503); a.s = (short) (x << 4); a.z = !a.z; return a.b + a.c * 2 + a.s * 3 + (a.z ? 1 : 0); }
    static int hashed(int x) { Object o = new Object(); int h = o.hashCode(); return h == System.identityHashCode(o) ? x : -1; }
    static int recursive(int n, Pair up) { Pair p = new Pair(up, n); return n == 0 ? depth(p) : recursive(n - 1, p); }
    static int depth(Pair p) { int d = 0; for (; p != null; p = (Pair) p.a) d++; return d; }

    public static void main(String[] args) {
        int n = Integer.parseInt(args[0]);
        int[] in = new int[100]; for (int i = 0; i < 100; i++) in[i] = i * i;
        for (int round = 0; round < 3; round++) {
            long[] s = new long[14]; int wrong = 0; String l = null;
            for (int x = 0; x < n; x++) {
                s[0] = s[0] * 31 + kinds(x * 77);
                s[1] = s[1] * 31 + find(in, x % 100);
                s[2] = s[2] * 31 + divided(x, x % 5000 == 4999 ? 0 : 3);
                String t = late(x, n - 1 - round); if (t != null) l = t;
                if (x % 4 == 0 && !across(x)) wrong++;
                s[3] = s[3] * 31 + loop(x & 15);
                s[4] = s[4] * 31 + chain(x & 7);
                s[5] = s[5] * 31 + perhaps(x);
                s[6] = s[6] * 31 + locked(x);
                s[7] = s[7] * 31 + asked(x);
                s[8] = s[8] * 31 + small(x);
                s[9] = s[9] * 31 + hashed(x);
                s[10] = s[10] * 31 + previous(x & 7);
                if (x % 16 == 0) s[11] = s[11] * 31 + recursive(x & 31, null);
                seen(x);
            }
            s[12] = find(in, "a name");
            Pair p = (Pair) kept;
            System.out.println(java.util.Arrays.toString(s) + " " + wrong + " " + l + " " + p.a + p.b);
        }
    }
}
