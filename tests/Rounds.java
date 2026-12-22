// Loops whose tests are made once before them: where a round would go wrong, where one would
// have but for a way out before it, where there is no round at all, and with counters at the
// ends of an int. The compiled code leaves those before the loop; what it did must have been
// done once. And references that change places in a loop the collector runs in the middle of.
public class Rounds {
    static long sum(int[] a, int n) {
        long s = 0;
        for (int i = 0; i < n; i++) s += a[i];
        return s;
    }

    static void number(int[] a, int from, int n) {
        for (int i = from; i < n; i++) a[i] += i;
    }

    static int find(int[] a, int n, int k) {
        for (int i = 0; i < n; i++) if (a[i] == k) return i;
        return -1;
    }

    static long down(int[] a, int from, int to) {
        long s = 0;
        for (int i = from; i >= to; i -= 3) s = s * 31 + a[i];
        return s;
    }

    static long by(int[] a, int from, int to, int step) {
        long s = 0;
        for (int i = from; i < to; i += step) s = s * 31 + a[i];
        return s;
    }

    static int count(int from, int to) {
        int c = 0;
        for (int i = from; i <= to; i += 7) c++;
        return c;
    }

    static long squares(int[] a) {
        long s = 0;
        for (int i = 0; i < a.length; i++) s += (long) a[i] * a[i];
        return s;
    }

    static long swap(int[] p, int[] q, int n) {
        long s = 0;
        for (int i = 0; i < n; i++) {
            s = s * 31 + p[i & 63];
            int[] t = p;
            p = q;
            q = t;
        }
        return s + p[0];
    }

    /** Loops of more rounds than there are between polls, that hold vectors as they are stopped. */
    static long lengthy(int r, int n) {
        long s = 0;
        for (int k = 0; k < 6; k++) {
            byte[] b = new byte[n];
            int[] c = new int[n];
            double[] d = new double[n];
            for (int i = 0; i < n; i++) b[i] = (byte) (r | 1);
            for (int i = 0; i < n; i++) c[i] = r + 7;
            for (int i = 0; i < n; i++) d[i] = 1.5;
            for (int i = 0; i < n; i++) c[i] = c[i] * 3 + r;
            int t = 0, u = 0;
            for (int i = 0; i < n; i++) t += c[i];
            for (int i = 0; i < n; i++) u += b[i];
            double e = 0;
            for (int i = 0; i < n; i++) e += d[i];
            s = s * 31 + t + u + (long) e;
        }
        return s;
    }

    static int turns;
    static int forever(int n) {
        int c = 0;
        for (int i = n - 5; i <= n; i++) c += i;
        return c;
    }

    static int[] numbers(int n, int by) {
        int[] a = new int[n];
        for (int i = 0; i < n; i++) a[i] = i * by - 1000000007;
        return a;
    }

    public static void main(String[] args) throws Exception {
        int rounds = Integer.parseInt(args[0]);
        Thread collector = new Thread(() -> {
            while (true) {
                System.gc();
                try { Thread.sleep(2); } catch (InterruptedException e) { return; }
            }
        });
        collector.setDaemon(true);
        collector.start();
        long h = 0;
        int thrown = 0;
        for (int r = 0; r < rounds; r++) {
            int[] a = numbers(100 + r % 70, 7919 * 104729), b = numbers(64, 13);
            // Most of the time nothing goes wrong; from halfway on now and then something does.
            boolean wrong = r > rounds / 2 && r % 11 == 0;
            h = h * 31 + lengthy(r, 9000 + r % 50);
            try { h = h * 31 + sum(wrong ? null : a, wrong ? r % 2 : a.length); } catch (NullPointerException e) { thrown++; }
            try { h = h * 31 + sum(a, wrong ? a.length + 1 : 50); } catch (ArrayIndexOutOfBoundsException e) { thrown++; }
            try { number(a, wrong ? r % 3 - 1 : 0, wrong ? a.length + 3 : a.length); } catch (ArrayIndexOutOfBoundsException e) { thrown++; }
            h = h * 31 + find(a, wrong ? 100000 : a.length, a[r % 90]);
            try { h = h * 31 + down(a, a.length - 1, wrong ? -5 : 0); } catch (ArrayIndexOutOfBoundsException e) { thrown++; }
            h = h * 31 + by(a, r % 5, a.length, 1 + r % 9);
            h = h * 31 + count(wrong ? Integer.MAX_VALUE - 200 : r % 100, wrong ? Integer.MAX_VALUE - 8 : 1000);
            h = h * 31 + squares(a);
            h = h * 31 + swap(numbers(64, r), b, 5000 + r % 2);
            for (int x : a) h = h * 31 + x;
        }
        for (int r = 0; r < 20000; r++) turns += forever(r);
        // This one never ends, and must not keep the collector from stopping it.
        Thread endless = new Thread(() -> turns += forever(Integer.MAX_VALUE));
        endless.setDaemon(true);
        endless.start();
        Thread.sleep(50);
        System.gc();
        System.out.println("hash " + h + " thrown " + thrown + " turns " + turns);
    }
}
