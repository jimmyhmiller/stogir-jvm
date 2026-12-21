import java.util.ArrayList;
import java.util.HashMap;

/**
 * Objects: fields of every kind, calls by every instruction, allocation, casts, stores that
 * fail and exceptions, each in methods called often enough to be compiled, and all of it
 * under a collector kept busy. What it works out is printed as one number.
 */
public class Objects {
    static class Every {
        boolean z; byte b; char c; short s; int i; long j; float f; double d; Object o;
        volatile boolean vz; volatile byte vb; volatile char vc; volatile short vs; volatile int vi; volatile long vj;
        volatile float vf; volatile double vd; volatile Object vo;
        static boolean sz; static byte sb; static char sc; static short ss; static int si; static long sj; static float sf;
        static double sd; static Object so;
        static volatile long svj; static volatile Object svo;
    }
    static final int KNOWN = Integer.parseInt("37");
    static final double KNOWN_D = Double.parseDouble("2.5");
    static final int[] TABLE = {3, 1, 4, 1, 5, 9, 2, 6};
    static final String NOTHING = null;

    static void set(Every e, long x, Object o) {
        e.z = (x & 1) != 0; e.b = (byte) x; e.c = (char) x; e.s = (short) x; e.i = (int) x; e.j = x; e.f = x; e.d = x * 0.5; e.o = o;
    }
    static void setVolatile(Every e, long x, Object o) {
        e.vz = (x & 2) != 0; e.vb = (byte) x; e.vc = (char) x; e.vs = (short) x; e.vi = (int) x; e.vj = x; e.vf = x; e.vd = x * 0.25; e.vo = o;
    }
    static void setStatic(long x, Object o) {
        Every.sz = (x & 4) != 0; Every.sb = (byte) x; Every.sc = (char) x; Every.ss = (short) x; Every.si = (int) x; Every.sj = x;
        Every.sf = x; Every.sd = x * 0.125; Every.so = o; Every.svj = x + 1; Every.svo = o;
    }
    static double sum(Every e) {
        return (e.z ? 1 : 0) + e.b + e.c + e.s + e.i + e.j + e.f + e.d + (e.vz ? 1 : 0) + e.vb + e.vc + e.vs + e.vi + e.vj + e.vf + e.vd;
    }
    static double sumStatic() {
        return (Every.sz ? 1 : 0) + Every.sb + Every.sc + Every.ss + Every.si + Every.sj + Every.sf + Every.sd + Every.svj;
    }
    static boolean same(Every e, Object o) { return e.o == o && e.vo == o && Every.so == o && Every.svo == o; }
    static int known(int i) { return KNOWN * i + TABLE[i & 7] + (int) KNOWN_D + (NOTHING == null ? 1 : 0); }

    interface Shape { double area(); default int sides() { return 0; } }
    static abstract class Named implements Shape {
        final String name; final int id;
        Named(String name, int id) { this.name = name; this.id = id; }
        abstract int weight(int x);
        final int twice() { return 2 * id; }
    }
    static class Square extends Named {
        final double side;
        Square(int id, double side) { super("square", id); this.side = side; }
        public double area() { return side * side; }
        public int sides() { return 4; }
        int weight(int x) { return x + id; }
    }
    static class Disc extends Named {
        final double r;
        Disc(int id, double r) { super("disc", id); this.r = r; }
        public double area() { return 3 * r * r; }
        int weight(int x) { return x ^ id; }
    }
    static class Rounded extends Square {
        Rounded(int id, double side) { super(id, side); }
        public double area() { return super.area() * 0.9; }
        int weight(int x) { return super.weight(x) * 3; }
    }
    static final class Lone implements Shape { public double area() { return 7; } }

    static Shape shape(int k) {
        switch (k & 3) {
            case 0: return new Square(k, k * 0.5);
            case 1: return new Disc(k, k * 0.25);
            case 2: return new Rounded(k, k * 0.125);
            default: return new Lone();
        }
    }
    static double measure(Shape s) {
        double r = s.area() + s.sides();
        if (s instanceof Named) { Named n = (Named) s; r += n.weight(5) + n.twice() + n.name.length(); }
        if (s instanceof Square) r += ((Square) s).side;
        return r;
    }

    static class Node { Node left, right; int key; Node(int key) { this.key = key; } }
    static Node insert(Node n, int key) {
        if (n == null) return new Node(key);
        if (key < n.key) n.left = insert(n.left, key); else if (key > n.key) n.right = insert(n.right, key);
        return n;
    }
    static long walk(Node n, int depth) { return n == null ? depth : walk(n.left, depth + 1) * 31 + walk(n.right, depth + 1) * 17 + n.key; }

    static Object[] fill(int n, int seed) {
        Object[] a = new Object[n];
        for (int i = 0; i < n; i++) a[i] = (i + seed) % 3 == 0 ? new int[i % 40] : (i + seed) % 3 == 1 ? new Node(i) : new long[i % 7][3];
        return a;
    }
    static long look(Object[] a) {
        long h = 0;
        for (Object o : a) {
            if (o instanceof int[]) { int[] x = (int[]) o; h = h * 31 + x.length; for (int v : x) h += v; }
            else if (o instanceof Node) h = h * 31 + ((Node) o).key;
            else if (o instanceof long[][]) { long[][] x = (long[][]) o; h = h * 31 + x.length; for (long[] y : x) h += y.length + y[1]; }
            else h = -h;
        }
        return h;
    }
    static int sizes(int n) {
        return new boolean[n].length + new byte[n + 1].length + new char[n + 2].length + new short[n + 3].length + new int[n].length
            + new float[n].length + new double[n].length + new long[n].length + new int[n][2][3].length + new Object[n].length;
    }
    static boolean clean(int n) {
        byte[] b = new byte[n]; long[] l = new long[n]; Node[] o = new Node[n];
        for (int i = 0; i < n; i++) if (b[i] != 0 || l[i] != 0 || o[i] != null) return false;
        java.util.Arrays.fill(b, (byte) -1); java.util.Arrays.fill(l, -1L);
        return true;
    }

    static class Odd extends RuntimeException { final int x; Odd(int x) { super(null, null, false, false); this.x = x; } }
    static int thrower(int i) { if (i % 97 == 0) throw new Odd(i); return i; }
    static int through(int i, Object o) { int r = thrower(i) + 1; return r + (o == null ? 0 : 1); }
    static int catcher(int i, Object o) {
        int before = i * 3;
        try { return through(i, o) + before; }
        catch (Odd e) { return -e.x - before; }
        finally { Every.si++; }
    }
    static Object cast(Object o) { return (Named) o; }
    static void put(Object[] a, int i, Object o) { a[i] = o; }
    static int size(int n) { return new int[n].length; }
    static int name(Named n) { return n.id; }
    static int fails(int i, Object[] strings) {
        int r = 0;
        try { cast(i % 101 == 0 ? "no" : null); r += 1; } catch (ClassCastException e) { r += 2; }
        try { put(strings, i & 7, i % 103 == 0 ? (Object) Integer.valueOf(i) : "s"); r += 4; } catch (ArrayStoreException e) { r += 8; }
        try { put(i % 107 == 0 ? null : strings, i & 7, null); r += 16; } catch (NullPointerException e) { r += 32; }
        try { size(i % 109 == 0 ? -1 : 3); r += 64; } catch (NegativeArraySizeException e) { r += 128; }
        try { name(i % 113 == 0 ? null : (Named) shape(0)); r += 256; } catch (NullPointerException e) { r += 512; }
        return r;
    }
    static double many(int a, long b, float c, double d, int e, Object f, short g, byte h, double i) {
        return a + b + c + d + e + (f == null ? 0 : 1) + g + h + i;
    }
    static long mixed(int i) {
        HashMap<Integer, String> m = new HashMap<>();
        ArrayList<Object> l = new ArrayList<>();
        for (int k = 0; k < 20; k++) { m.put(k * i, "v" + k); l.add(m.get(k * i)); }
        long h = 0;
        for (Object o : l) h = h * 31 + o.hashCode();
        StringBuilder s = new StringBuilder();
        for (int k = 0; k < 10; k++) s.append(k).append(',').append(i & 15);
        return h * 31 + s.toString().hashCode();
    }

    public static void main(String[] args) {
        int rounds = Integer.parseInt(args[0]);
        long h = 0;
        Every e = new Every();
        Every[] old = new Every[64];
        String[] strings = new String[8];
        Node root = null;
        java.util.Random r = new java.util.Random(7);
        for (int i = 0; i < rounds; i++) {
            Object o = (i & 1) == 0 ? new Node(i) : e;
            long x = r.nextLong() >> (i & 31);
            set(e, x, o); setVolatile(e, x * 3, o); setStatic(x * 5, o);
            old[i & 63] = e;
            h = h * 31 + Double.doubleToLongBits(sum(e) + sumStatic()) + (same(e, o) ? 1 : 0) + known(i);
            if ((i & 7) == 0) e = new Every();
            h = h * 31 + Double.doubleToLongBits(measure(shape(i)));
            root = i % 500 == 0 ? null : insert(root, r.nextInt(1000));
            if (i % 50 == 0) h = h * 31 + walk(root, 0);
            if (i % 4 == 0) h = h * 31 + look(fill(i % 30, i));
            h = h * 31 + sizes(i % 50);
            if (!clean(i % 200)) throw new AssertionError("a new array is not all zero");
            h = h * 31 + catcher(i, o) + fails(i, strings);
            h += (long) many(i, i * 2L, i, 0.5, 3, o, (short) i, (byte) i, 2.0);
            if (i % 10 == 0) h = h * 31 + mixed(i);
        }
        for (Every x : old) h = h * 31 + (x == null ? 0 : Double.doubleToLongBits(sum(x)));
        System.out.println("hash " + h + " finals " + Every.si);
    }
}
