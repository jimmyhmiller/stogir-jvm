// Compiled loops that run for a long time while another thread keeps asking for full
// collections: each collection waits until every thread is at a safepoint, so it only
// finishes if the loops poll.
public class Safepoints {
    static double harmonic(int n) {
        double s = 0;
        for (int i = 1; i <= n; i++) s += 1.0 / i;
        return s;
    }

    static long mix(long x, int n) {
        for (int i = 0; i < n; i++) x = x * 6364136223846793005L + 1442695040888963407L;
        return x;
    }

    public static void main(String[] args) throws Exception {
        for (int i = 0; i < 20000; i++) { harmonic(100); mix(i, 100); }
        Thread collector = new Thread(() -> {
            for (int i = 0; i < 200; i++) { System.gc(); try { Thread.sleep(5); } catch (InterruptedException e) { return; } }
        });
        long start = System.nanoTime();
        collector.start();
        double h = 0; long m = 0;
        for (int i = 0; i < 20; i++) { h += harmonic(50_000_000); m ^= mix(i, 50_000_000); }
        collector.join();
        System.out.println("harmonic " + h + " mix " + m + " in " + (System.nanoTime() - start) / 1_000_000 + " ms");
    }
}
