// Static methods on numbers, run often enough to be compiled; each prints what it got, so
// a run under Stogir can be checked against one in the interpreter.
public class Kernels {
    static int collatz(long n) {
        int steps = 0;
        while (n != 1) {
            n = (n & 1) == 0 ? n >> 1 : 3 * n + 1;
            steps++;
        }
        return steps;
    }

    static long sum(int n) {
        long s = 0;
        for (int i = 0; i < n; i++) s += i ^ (i >>> 3);
        return s;
    }

    static double harmonic(int n) {
        double s = 0;
        for (int i = 1; i <= n; i++) s += 1.0 / i;
        return s;
    }

    static float floats(int n) {
        float x = 0.5f;
        for (int i = 0; i < n; i++) x = x * 1.0001f + (float) i / (i + 1);
        return x;
    }

    static int switches(int n) {
        int a = 0;
        for (int i = 0; i < n; i++) {
            switch (i % 7) {
                case 0: a += 3; break;
                case 1: a ^= i; break;
                case 2: a -= i >> 2; break;
                case 5: a = a * 31 + 7; break;
                default: a++;
            }
        }
        return a;
    }

    static int conversions(int n) {
        int h = 0;
        for (int i = -n; i < n; i++) {
            double d = i * 1.7e9;
            h = h * 31 + (int) d + (int) (long) d + (byte) i + (char) i + (short) (i * 1000) + (int) (float) d;
            h ^= Double.compare(d, 0.5) + Long.compare(i, 3);
        }
        return h;
    }

    static boolean odd(int x) { return (x & 1) == 1; }

    public static void main(String[] args) {
        int rounds = args.length > 0 ? Integer.parseInt(args[0]) : 20000;
        long check = 0;
        for (int r = 0; r < rounds; r++) {
            check += collatz(27 + (r % 1000));
            check += sum(1000 + r % 7);
            check += (long) harmonic(200 + r % 3);
            check += (long) floats(100);
            check += switches(300);
            check += conversions(50);
            check += odd(r) ? 1 : 0;
        }
        System.out.println("collatz " + collatz(837799) + " sum " + sum(100000) + " harmonic " + harmonic(1000000));
        System.out.println("floats " + floats(1000) + " switches " + switches(100000) + " conversions " + conversions(1000));
        System.out.println("check " + check);
    }
}
