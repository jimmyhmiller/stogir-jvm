/** Calls whose receivers are of several classes: as many of each, some with a method in common, one that hardly ever comes, and one that comes late. */
public class Ways {
    interface Shape { int area(int x); }
    static abstract class Base implements Shape {
        int seen;
        abstract int kind(int x);
        int shared(int x) { seen += x & 3; return x * 7 + seen; }
    }
    static class A extends Base { public int area(int x) { return x + 1; } int kind(int x) { return x ^ 1; } }
    static class B extends Base { public int area(int x) { return x * 3; } int kind(int x) { return x ^ 2; } }
    static class C extends B { int kind(int x) { return x - 5; } int shared(int x) { return x * 11; } }
    static class D extends A { public int area(int x) { seen++; return x - seen; } }
    static class E extends Base { public int area(int x) { return x << 2; } int kind(int x) { return ~x; } }
    static class F extends E { public int area(int x) { if ((x & 1023) == 1023) throw new IllegalStateException("F " + x); return x; } }

    static int iface(Shape s, int x) { return s.area(x); }
    static int virt(Base s, int x) { return s.kind(x) + s.shared(x); }
    static long go(Base[] of, int n) {
        long sum = 0;
        for (int i = 0; i < n; i++) {
            Base s = of[i % of.length];
            try { sum = sum * 31 + iface(s, i) + virt(s, i); }
            catch (IllegalStateException e) { sum += e.getMessage().length(); }
            catch (NullPointerException e) { sum ^= i; }
        }
        return sum;
    }
    // Each has call sites of its own only if it is inlined; these are apart from the start.
    static long rare(Base a, Base b, Base c, int n) {
        long sum = 0;
        for (int i = 0; i < n; i++) {
            Base s = i % 5000 == 4999 ? c : (i & 1) == 0 ? a : b;
            sum = sum * 17 + s.kind(i);
        }
        return sum;
    }
    static long most(Base a, Base b, Base c, Base d, int n) {
        long sum = 0;
        for (int i = 0; i < n; i++) {
            Shape s = i % 20 != 0 ? a : i % 60 == 0 ? b : i % 60 == 20 ? c : d;
            sum = sum * 13 + s.area(i);
        }
        return sum;
    }
    static long two(Base a, Base b, int n) {
        long sum = 0;
        for (int i = 0; i < n; i++) sum = sum * 19 + ((i & 3) == 0 ? a : b).kind(i);
        return sum;
    }

    public static void main(String[] args) {
        int n = Integer.parseInt(args[0]);
        Base[][] mixes = {
            {new A(), new B(), new C()}, {new A(), new B(), new C(), new D()},
            {new A(), new B(), new C(), new D(), new E()}, {new A(), new B(), new C(), new D(), new E(), new F()},
            {new A(), new A(), new A(), new B(), null}, {new F(), new E(), new F()},
        };
        for (int round = 0; round < 4; round++) {
            for (Base[] m : mixes) System.out.println(m.length + " " + go(m, n));
            System.out.println("rare " + rare(new A(), new B(), new C(), n) + " " + rare(new A(), new B(), new E(), n));
            System.out.println("most " + most(new A(), new B(), new D(), new E(), n));
            // Another class than the two so far, once they have been compiled for.
            System.out.println("two " + two(new A(), new B(), n) + (round < 2 ? "" : " " + two(new C(), new E(), n)));
        }
    }
}
