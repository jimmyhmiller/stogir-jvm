// Static methods on arrays, each checked against what it should give, with indexes and
// divisors that go wrong now and then, so that the compiled code has to go back to the
// interpreter to throw.
public class Arrays {
    static int sieve(boolean[] composite) {
        int n = composite.length, count = 0;
        for (int i = 2; i < n; i++) {
            if (!composite[i]) {
                count++;
                for (int j = i + i; j < n; j += i) composite[j] = true;
            }
        }
        return count;
    }

    static long dot(int[] a, long[] b) {
        long s = 0;
        for (int i = 0; i < a.length; i++) s += a[i] * b[i];
        return s;
    }

    static double matmul(double[] a, double[] b, double[] c, int n) {
        for (int i = 0; i < n; i++)
            for (int j = 0; j < n; j++) {
                double s = 0;
                for (int k = 0; k < n; k++) s += a[i * n + k] * b[k * n + j];
                c[i * n + j] = s;
            }
        return c[n * n - 1];
    }

    static int pick(int[] a, int i) { return a[i]; }

    static int divide(int x, int y) { return x / y + x % y; }
    static long divide(long x, long y) { return x / y + x % y * 3; }
    static long negated(int x, long y) { return x / -1 + x % -1 + y / -1 + y % -1; }

    static long chars(char[] s, short[] t, byte[] u) {
        long h = 0;
        for (int i = 0; i < s.length; i++) h = h * 31 + s[i] + t[i] + u[i];
        return h;
    }

    public static void main(String[] args) {
        // With an argument, the collector runs all the while, moving the arrays the
        // compiled loops are in the middle of.
        if (args.length > 0) {
            Thread t = new Thread(() -> {
                while (true) {
                    System.gc();
                    try { Thread.sleep(2); } catch (InterruptedException e) { return; }
                }
            });
            t.setDaemon(true);
            t.start();
        }
        int[] a = new int[1000]; long[] b = new long[1000];
        for (int i = 0; i < 1000; i++) { a[i] = i * 7 - 300; b[i] = i * 13L; }
        double[] x = new double[64 * 64], y = new double[64 * 64], z = new double[64 * 64];
        for (int i = 0; i < x.length; i++) { x[i] = i * 0.5; y[i] = 1.0 / (i + 1); }
        char[] s = new char[300]; short[] t = new short[300]; byte[] u = new byte[300];
        for (int i = 0; i < 300; i++) { s[i] = (char) (i * 300); t[i] = (short) (i * -200); u[i] = (byte) (i * 3); }
        long check = 0, thrown = 0, divided = 0;
        int rounds = args.length > 0 ? Integer.parseInt(args[0]) : 20000;
        for (int r = 0; r < rounds; r++) {
            check += sieve(new boolean[1000 + r % 10]);
            check += dot(a, b);
            if (r % 100 == 0) check += (long) matmul(x, y, z, 64);
            try { check += pick(a, r % 1001); } catch (ArrayIndexOutOfBoundsException e) { thrown++; }
            try { check += divide(r * 31, r % 97); } catch (ArithmeticException e) { thrown++; }
            divided = divided * 31 + divide(r % 3 == 0 ? Long.MIN_VALUE : r * 77777777777L, r % 5 - 5) + divide(Integer.MIN_VALUE + r % 2, r % 3 - 3)
                + negated(r % 2 == 0 ? Integer.MIN_VALUE : r, r % 3 == 0 ? Long.MIN_VALUE : -r);
            try { check += pick(r % 500 == 0 ? null : a, 3); } catch (NullPointerException e) { thrown++; }
            check += chars(s, t, u);
        }
        System.out.println("check " + check + " thrown " + thrown + " divide " + divide(Integer.MIN_VALUE, -1) + " " + divide(-7, 2) + " " + divided);
    }
}
