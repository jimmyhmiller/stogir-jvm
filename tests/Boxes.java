import java.util.ArrayList;
import java.util.HashMap;

/** Numbers as objects, and other objects, that are made on some of the ways that meet, or on none, or only once something sees them. */
public class Boxes {
    static final class Pair { final Object a, b; Pair(Object a, Object b) { this.a = a; this.b = b; } }
    static final class Node { int n; Object o; Node next; Node(int n, Object o) { this.n = n; this.o = o; } }
    static Object kept, also;
    static Object[] many = new Object[64];
    static int calls;

    static Object add(Object x, Object y) {
        if (x instanceof Integer && y instanceof Integer) {
            long s = (long) (Integer) x + (Integer) y;
            if (s == (int) s) return (int) s;
            return (double) s;
        }
        return num(x) + num(y);
    }
    static Object times(Object x, Object y) { return num(x) * num(y); }
    static double num(Object x) { return x instanceof Number ? ((Number) x).doubleValue() : x == null ? 0 : Double.parseDouble(x.toString()); }
    static Object narrow(double d) { int i = (int) d; if (i == d) return i; return d; }

    static double sums(int x) { return num(add(times(x, 0.5), add(x, x + 1))); }
    static Object mixed(int x) { Object r = narrow(x * 0.5); return add(r, 1); }
    // The same object, wherever it is seen from, on whichever way it was made.
    static int same(int x) {
        Node n = new Node(x, null), other = n;
        if ((x & 1) == 0) kept = n;
        if ((x & 3) == 0) also = other;
        n.n += 3;
        int r = other.n + (n == other ? 1 : 0);
        if ((x & 3) == 0) r += (kept == also ? 10 : 0) + (kept == n ? 100 : 0) + ((Node) also).n;
        return r;
    }
    // Two that become one, and one that is seen by two names on one way only.
    static int either(int x) {
        Node p = new Node(x, "p"), q = new Node(x * 2, "q");
        Node r = (x & 1) == 0 ? p : q;
        Node s = (x & 2) == 0 ? p : q;
        r.n += 5;
        return p.n * 3 + q.n * 5 + s.n * 7 + (r == s ? 1 : 0) + (r == p ? 2 : 0) + (s == q ? 4 : 0) + ((String) r.o).charAt(0);
    }
    static int fresh(int x) { Node r; if ((x & 1) == 0) r = new Node(x, x); else r = new Node(-x, x * 0.25); r.n++; return r.n + r.o.hashCode(); }
    static int inside(int x) {
        Pair p = (x & 1) == 0 ? new Pair(new Node(x, null), x) : new Pair(new Node(x + 1, null), x + 0.5);
        ((Node) p.a).n *= 2;
        return ((Node) p.a).n + ((Number) p.b).intValue();
    }
    static int nothing(int x) { Integer i = x % 3 == 0 ? null : Integer.valueOf(x); return i == null ? -1 : i; }
    // What valueOf promises of small numbers, and of the same object.
    static int identity(int x) {
        Integer a = x, b = x; Long c = (long) x, d = (long) x; Character e = (char) x, f = (char) x; Byte g = (byte) x, h = (byte) x; Short i = (short) x, j = (short) x;
        Object o = a, p = a;
        boolean small = x >= -128 && x < 128;
        int r = 0;
        if (small && (a != b || c != d || g != h || i != j)) r |= 1;
        if (x >= 0 && x < 128 && e != f) r |= 2;
        if (o != p || a != o) r |= 4;
        if (!a.equals(b) || !c.equals(d)) r |= 8;
        return r;
    }
    static int stored(int x) { Integer a = x; many[1] = a; many[2] = a; many[3] = x; return (many[1] == many[2] ? 1 : 0) + (many[1] == a ? 2 : 0) + ((Integer) many[3]).intValue(); }
    static String late(int x, int odd) {
        Object a = add(x, 1), b = (x & 1) == 0 ? narrow(x * 0.5) : times(x, 3); Pair p = new Pair(a, b);
        Node n = (x & 2) == 0 ? new Node(x, p) : new Node(-x, a);
        if (x == odd) return a + " " + b + " " + n.n + " " + (n.o == p) + " " + (n.o == a) + " " + p.b.equals(b) + " " + a.getClass() + b.getClass();
        return null;
    }
    static Object small(int x, int odd) { Integer i = x & 127; Object o = i; if (x == odd) { boolean same = o == (Object) Integer.valueOf(x & 127); return "small " + same + i; } return null; }
    static int divided(int x, int by) { Integer i = x; Node n = new Node(x, i); try { n.n = i / by; } catch (ArithmeticException e) { return n.n + ((Integer) n.o) * 7; } return n.n; }

    // Round loops: carried, changed every round, changed on some, seen in some.
    static double count(int n) { Object i = 0, s = 0.0; while (num(i) < n) { s = add(s, times(i, 0.5)); i = add(i, 1); } return num(s); }
    static int numbers(int n) { Integer i = 0, s = 1; for (; i < n; i++) s = s * 31 + i; return s; }
    static long doubled(int n) { Double d = 1.5; Long l = 1L; for (int i = 0; i < n; i++) { d = d * 1.25 + i; l = l * 3 + d.intValue(); } return l + d.longValue(); }
    static double last(Object[] x, int n) { Object last = x[0]; double s = 0; for (int i = 1; i < n; i++) { last = x[i] = add(times(last, 0.25), x[i]); s += num(last); } return s; }
    static int swapped(int n) { Integer a = 1, b = 2; for (int i = 0; i < n; i++) { Integer t = a; a = b; b = t + i; } return a * 3 + b; }
    static int walked(int n) { Node a = new Node(0, null), b = new Node(1, null); int same = 0; for (int i = 0; i < n; i++) { Node t = a; a = b; b = t; a.n += i; if (a == t) same++; } return a.n * 3 + b.n + same * 1000; }
    static int sometimes(int n) { Node c = new Node(0, null); for (int i = 0; i < n; i++) { c.n += i; if (i % 7 == 6) { many[i & 63] = c; c = new Node(c.n, null); } } return c.n; }
    static int nested(int n) { Integer s = 0; for (Integer i = 0; i < n; i++) for (Integer j = 0; j < i; j++) { s += i * j; if ((s & 1023) == 77) many[5] = s; } return s; }
    static int left(int n, int odd) { Integer s = 0; Node c = new Node(1, 2.5); for (int i = 0; i < n; i++) { s += i; c.o = (Double) c.o + s; if (s == odd) return s.hashCode() + c.o.hashCode(); } return s; }
    static Object garbage(int x) { Object[] g = new Object[100]; many[x & 63] = g; if (++calls % 8000 == 0) System.gc(); return g; }
    static double across(int x) { Object a = times(x, 0.5); Pair p = new Pair(a, "s" + x); garbage(x); Object b = add(a, 1); many[7] = b; return num(b) + ((String) p.b).length() + num(p.a); }
    static int listed(int n) { ArrayList<Integer> l = new ArrayList<>(); HashMap<Integer, Integer> m = new HashMap<>(); for (int i = 0; i < n; i++) { l.add(i * 100); m.merge(i % 5, i, Integer::sum); } int s = 0; for (Integer i : l) s += i; for (Integer v : m.values()) s = s * 3 + v; return s; }
    static int locked(int x) { Object o = (x & 1) == 0 ? new Node(x, null) : new Pair(x, x); synchronized (o) { return o instanceof Node ? ((Node) o).n : (Integer) ((Pair) o).a; } }

    public static void main(String[] args) {
        int n = Integer.parseInt(args[0]);
        for (int round = 0; round < 3; round++) {
            double d = 0; long s = 0; int wrong = 0; String l = "";
            Object[] xs = new Object[40];
            for (int x = 0; x < n; x++) {
                d = d * 0.5 + sums(x) + num(mixed(x)) + across(x);
                s = s * 31 + same(x); s = s * 31 + either(x); s = s * 31 + fresh(x); s = s * 31 + inside(x); s = s * 31 + nothing(x);
                wrong |= identity(x % 400 - 200); s = s * 31 + stored(x); s = s * 31 + divided(x, x % 5000 == 4999 ? 0 : 3);
                String t = late(x, n - 1 - round); if (t != null) l += t;
                Object u = small(x, n - 1 - round); if (u != null) l += " " + u;
                d += count(x & 15); s = s * 31 + numbers(x & 31); s = s * 31 + doubled(x & 15);
                for (int i = 0; i < 40; i++) xs[i] = (i & 3) == 0 ? (Object) (x + i) : (Object) (x * 0.125 + i);
                d += last(xs, 40); s = s * 31 + swapped(x & 15); s = s * 31 + walked(x & 15); s = s * 31 + sometimes(x & 31);
                if ((x & 7) == 0) { s = s * 31 + nested(x & 15); s = s * 31 + listed(x & 31); }
                s = s * 31 + left(20, x == n - 1 - round ? 55 : -1); s = s * 31 + locked(x);
            }
            System.out.println("boxes " + d + " " + s + " wrong " + wrong + " " + l);
        }
    }
}
