/** Switches that go only some of their ways for long, and then others: what is compiled leaves out those never gone. */
public class Switches {
    static int seen;

    // A small interpreter: one method that goes round a switch.
    static long run(byte[] code, long a, int rounds) {
        long[] stack = new long[8];
        int top = 0, at = 0;
        stack[0] = a;
        while (true) {
            int op = code[at++];
            switch (op) {
                case -20: stack[top] += 3; break;
                case -19: stack[top] *= 5; break;
                case -7: stack[++top] = at; break;
                case -6: top--; stack[top] ^= stack[top + 1]; break;
                case 0: if (--rounds > 0) at = 0; break;
                case 1: stack[top] -= rounds; break;
                case 2: stack[top] = Long.rotateLeft(stack[top], 7); break;
                case 3: case 4: stack[top] += op; break;
                case 5: return stack[top];
                case 40: seen++; break;
                case 41: stack[top] /= (rounds % 3); break;
                case 90: throw new IllegalStateException("op " + stack[top]);
                default: stack[top] ^= op;
            }
        }
    }

    // What is on the stack under what the switch goes by is there after it, whichever way it goes.
    static int under(int k, int x) {
        return x * 7 + pick(x, k) - (k > 3 ? x : switch (k) { case 0 -> x + 1; case 1 -> x ^ 5; case 2 -> { seen += x; yield 9; } default -> -x; });
    }

    static int pick(int x, int k) {
        switch (k) {
            case 1000: return x;
            case -1000: return x + 1;
            case 70000: return x + 2;
            case 5: return x + 3;
            default: return x - k;
        }
    }

    static String name(Object o, int k) {
        String s = "s" + k % 5;
        switch (s) {
            case "s0": return "zero";
            case "s1": return o.toString();
            case "s4": return s + o;
            default: return s;
        }
    }

    // The way out of the loop is a way of the switch, and a number held in no object goes past it.
    static long out(int n, int stop) {
        long sum = 0;
        Long last = 0L;
        for (int i = 0; ; i++) {
            Long now = sum + i;
            switch (i == n ? stop : i & 3) {
                case 0: sum += 1; break;
                case 1: sum += last; break;
                case 2: sum ^= now; break;
                case 3: break;
                case 8: return sum + now;
                case 9: seen += now.hashCode(); return sum;
                default: return -now;
            }
            last = now;
        }
    }

    public static void main(String[] args) {
        int n = Integer.parseInt(args[0]);
        byte[][] codes = {
            {-20, -19, 0, 5}, {-20, -7, -6, 0, 5}, {1, 2, 0, 5}, {3, 4, -20, 0, 5}, {77, 0, 5}, {40, -19, 0, 5},
            {-20, 41, 0, 5}, {2, -7, 1, -6, 0, 90}};
        long all = 0;
        for (int c = 0; c < codes.length; c++) {
            for (int i = 0; i < n / 20; i++) {
                try { all = all * 31 + run(codes[c], i, 40); }
                catch (ArithmeticException | IllegalStateException e) { all = all * 31 + e.getClass().getName().hashCode(); }
            }
            System.out.println("run " + c + " " + all + " " + seen);
        }
        int[] keys = {0, 1, 7, 2, 1000, 3, -1000, 70000, 5, Integer.MIN_VALUE, Integer.MAX_VALUE};
        for (int k = 0; k < keys.length; k++) {
            for (int i = 0; i < n; i++) all = all * 31 + under(keys[i % (k + 1)], i);
            System.out.println("under " + k + " " + all + " " + seen);
        }
        for (int k = 1; k <= 5; k++) {
            for (int i = 0; i < n; i++) all = all * 31 + name(i, i % k).hashCode();
            System.out.println("name " + k + " " + all);
        }
        for (int stop = 7; stop < 11; stop++) {
            for (int i = 0; i < n / 10; i++) all = all * 31 + out(50 + i % 9, stop);
            System.out.println("out " + stop + " " + all + " " + seen);
        }
    }
}
