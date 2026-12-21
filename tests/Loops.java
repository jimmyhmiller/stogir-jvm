// Array kernels, each timed on its own once compiled: the best of several runs.
public class Loops {
    static int sieve(boolean[] composite) {
        int n = composite.length, count = 0;
        for (int i = 2; i < n; i++) composite[i] = false;
        for (int i = 2; i < n; i++)
            if (!composite[i]) { count++; for (int j = i + i; j < n; j += i) composite[j] = true; }
        return count;
    }
    static long dot(int[] a, int[] b) { long s = 0; for (int i = 0; i < a.length; i++) s += (long) a[i] * b[i]; return s; }
    static double matmul(double[] a, double[] b, double[] c, int n) {
        for (int i = 0; i < n; i++)
            for (int j = 0; j < n; j++) {
                double s = 0;
                for (int k = 0; k < n; k++) s += a[i * n + k] * b[k * n + j];
                c[i * n + j] = s;
            }
        return c[n * n - 1];
    }
    static int hash(byte[] s) { int h = 0; for (int i = 0; i < s.length; i++) h = 31 * h + s[i]; return h; }
    static int insertion(int[] a) {
        for (int i = 1; i < a.length; i++) {
            int x = a[i], j = i - 1;
            while (j >= 0 && a[j] > x) { a[j + 1] = a[j]; j--; }
            a[j + 1] = x;
        }
        return a[a.length / 2];
    }
    static void fill(int[] a, int seed) { for (int i = 0; i < a.length; i++) { seed = seed * 1103515245 + 12345; a[i] = seed >>> 8; } }

    interface Kernel { long run(); }

    static void time(String name, Kernel k) {
        long best = Long.MAX_VALUE, check = 0;
        for (int r = 0; r < 12; r++) {
            long t = System.nanoTime();
            check = k.run();
            best = Math.min(best, System.nanoTime() - t);
        }
        System.out.println(name + " " + best / 1000 + " us " + check);
    }

    public static void main(String[] args) {
        boolean[] c = new boolean[5_000_000];
        int[] a = new int[4_000_000], b = new int[4_000_000];
        fill(a, 1); fill(b, 2);
        double[] x = new double[200 * 200], y = new double[200 * 200], z = new double[200 * 200];
        for (int i = 0; i < x.length; i++) { x[i] = i * 0.25; y[i] = 1.0 / (i + 1); }
        byte[] s = new byte[10_000_000];
        for (int i = 0; i < s.length; i++) s[i] = (byte) (i * 7);
        int[] u = new int[8000];
        boolean[] c0 = new boolean[100]; int[] a0 = new int[100]; double[] x0 = new double[16]; byte[] s0 = new byte[100]; int[] u0 = new int[50];
        for (int i = 0; i < 30000; i++) { sieve(c0); dot(a0, a0); matmul(x0, x0, x0, 4); hash(s0); fill(u0, i); insertion(u0); }
        time("sieve", () -> sieve(c));
        time("dot", () -> dot(a, b));
        time("matmul", () -> (long) matmul(x, y, z, 200));
        time("hash", () -> hash(s));
        time("insertion", () -> { fill(u, 3); return insertion(u); });
    }
}
