// Numeric kernels, each timed on its own once compiled: the best of several runs.
public class Numbers {
    static double harmonic(int n) { double s = 0; for (int i = 1; i <= n; i++) s += 1.0 / i; return s; }
    static long mix(long x, int n) { for (int i = 0; i < n; i++) x = x * 6364136223846793005L + 1442695040888963407L; return x; }
    static int collatz(long n) { int steps = 0; while (n != 1) { n = (n & 1) == 0 ? n >> 1 : 3 * n + 1; steps++; } return steps; }
    static long collatzAll(int n) { long s = 0; for (int i = 1; i < n; i++) s += collatz(i); return s; }
    static long bits(int n) { long s = 0; for (int i = 0; i < n; i++) s += (i ^ (i >>> 3)) & (i << 1 | 1); return s; }
    static double poly(int n) { double x = 0.5, s = 0; for (int i = 0; i < n; i++) { s = s * x + 1.25; s = s - (long) s; } return s; }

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
        for (int i = 0; i < 30000; i++) { harmonic(50); mix(i, 50); collatz(27); bits(50); poly(50); }
        time("harmonic", () -> (long) (harmonic(20_000_000) * 1e6));
        time("mix", () -> mix(7, 50_000_000));
        time("collatz", () -> collatzAll(300_000));
        time("bits", () -> bits(50_000_000));
        time("poly", () -> (long) (poly(20_000_000) * 1e9));
    }
}
