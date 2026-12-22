import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** What the JDK does with strings by the word, against the same done a char at a time. */
public class Strings {
    static int wrong;
    static void same(String what, int n, int at, long is, long should) {
        if (is != should && wrong++ < 20) System.out.println(what + " of " + n + " at " + at + ": " + is + ", not " + should);
    }

    static char[] chars(int n, int wideAt) {
        char[] c = new char[n];
        for (int i = 0; i < n; i++) c[i] = (char) (32 + (i * 7 + n) % 90 + (i % 5 == 4 ? 128 : 0));
        if (wideAt >= 0 && wideAt < n) c[wideAt] = (char) (0x100 + wideAt % 3 * 0x1f00);
        return c;
    }
    static long sum(char[] c) { long s = 7; for (int i = 0; i < c.length; i++) s = s * 31 + c[i]; return s; }

    /** Chars to a string and back: compress, and inflate if they fit. */
    static void there(char[] c, int n, int at) {
        String s = new String(c);
        same("length", n, at, s.length(), n);
        long h = 7; for (int i = 0; i < n; i++) h = h * 31 + s.charAt(i);
        same("chars", n, at, h, sum(c));
        same("back", n, at, sum(s.toCharArray()), sum(c));
        char[] wide = new char[n + 3];
        s.getChars(0, n, wide, 2);
        for (int i = 0; i < n; i++) if (wide[i + 2] != c[i]) { same("getChars", n, at, wide[i + 2], c[i]); break; }
        same("after", n, at, wide[n + 2] + wide[0] + wide[1], 0);
    }
    static void part(char[] c, int from, int n) {
        String s = new String(c, from, n);
        for (int i = 0; i < n; i++) if (s.charAt(i) != c[from + i]) { same("part", n, from, s.charAt(i), c[from + i]); break; }
        String t = new StringBuilder("\u0416").append(s).toString();
        for (int i = 0; i < n; i++) if (t.charAt(i + 1) != c[from + i]) { same("widened", n, from, t.charAt(i + 1), c[from + i]); break; }
        String u = t.substring(1);
        same("narrowed", n, from, u.equals(s) ? 1 : 0, 1);
    }
    static void find(String s, char[] c, char x, int from) {
        int should = -1;
        for (int i = from; i < c.length; i++) if (c[i] == x) { should = i; break; }
        same("indexOf " + (int) x, c.length, from, s.indexOf(x, from), should);
    }
    static void compare(char[] a, char[] b) {
        String s = new String(a), t = new String(b);
        int n = Math.min(a.length, b.length), should = a.length - b.length;
        for (int i = 0; i < n; i++) if (a[i] != b[i]) { should = a[i] - b[i]; break; }
        same("compareTo", a.length, b.length, s.compareTo(t), should);
        same("equals", a.length, b.length, s.equals(t) ? 1 : 0, Arrays.equals(a, b) ? 1 : 0);
    }
    static void bytes(byte[] b, int from, int n) {
        String s = new String(b, from, n, StandardCharsets.UTF_8);
        int ascii = 0;
        while (ascii < n && b[from + ascii] >= 0) ascii++;
        for (int i = 0; i < ascii; i++) if (s.charAt(i) != b[from + i]) { same("utf8", n, from, s.charAt(i), b[from + i]); break; }
        same("ascii", n, from, ascii == n ? s.length() : s.length() > ascii ? n : -1, n);
    }

    /** Some of one array to another, or to itself further on or back; each against a loop. */
    static void move(int n, int from, int to, boolean self) {
        byte[] b = new byte[90], c = new byte[90];
        for (int i = 0; i < 90; i++) { b[i] = (byte) (i * 3 + 1); c[i] = (byte) (200 - i); }
        byte[] d = self ? b : c, should = d.clone(), of = b.clone();
        for (int i = 0; i < n; i++) should[to + i] = of[from + i];
        System.arraycopy(b, from, d, to, n);
        same("moved", n, from * 1000 + to, Arrays.equals(d, should) ? 1 : 0, 1);
        for (int i = 0; i < 90; i++) if (d[i] != should[i]) { same("byte " + i, n, from * 1000 + to, d[i], should[i]); break; }
        char[] w = new char[90]; long[] l = new long[90]; int[] x = new int[90]; short[] h = new short[90]; double[] g = new double[90]; boolean[] z = new boolean[90];
        for (int i = 0; i < 90; i++) { w[i] = (char) (i * 701); l[i] = i * 0x100000001L; x[i] = -i * 65537; h[i] = (short) (i * 999); g[i] = i / 3.0; z[i] = i % 3 == 0; }
        long[] l0 = l.clone(); char[] w0 = w.clone(); int[] x0 = x.clone(); short[] h0 = h.clone(); double[] g0 = g.clone(); boolean[] z0 = z.clone();
        System.arraycopy(w, from, w, to, n); System.arraycopy(l, from, l, to, n); System.arraycopy(x, from, x, to, n);
        System.arraycopy(h, from, h, to, n); System.arraycopy(g, from, g, to, n); System.arraycopy(z, from, z, to, n);
        int bad = 0;
        for (int i = 0; i < 90; i++) {
            int k = i >= to && i < to + n ? i - to + from : i;
            if (w[i] != w0[k] || l[i] != l0[k] || x[i] != x0[k] || h[i] != h0[k] || g[i] != g0[k] || z[i] != z0[k]) bad++;
        }
        same("others moved", n, from * 1000 + to, bad, 0);
    }
    static int refused(byte[] a, int from, byte[] b, int to, int n) {
        try { System.arraycopy(a, from, b, to, n); return 0; }
        catch (IndexOutOfBoundsException e) { return 1; }
        catch (NullPointerException e) { return 2; }
    }
    static void hashes(int n, int r) {
        byte[] b = new byte[n]; char[] c = new char[n]; short[] h = new short[n]; int[] x = new int[n];
        int hb = 1, hc = 1, hh = 1, hx = 1;
        for (int i = 0; i < n; i++) {
            int v = (i + r) * 0x9E3779B9; b[i] = (byte) (v >> 7); c[i] = (char) (v >> 9); h[i] = (short) (v >> 5); x[i] = v;
            hb = hb * 31 + b[i]; hc = hc * 31 + c[i]; hh = hh * 31 + h[i]; hx = hx * 31 + x[i];
        }
        same("bytes hash", n, r, Arrays.hashCode(b), hb); same("chars hash", n, r, Arrays.hashCode(c), hc);
        same("shorts hash", n, r, Arrays.hashCode(h), hh); same("ints hash", n, r, Arrays.hashCode(x), hx);
        int s = 0, w = 0; char[] p = chars(n, -1), q = chars(n, r % 41);
        for (int i = 0; i < n; i++) { s = s * 31 + p[i]; w = w * 31 + q[i]; }
        same("string hash", n, r, new String(p).hashCode(), s); same("wide hash", n, r, new String(q).hashCode(), w);
    }

    static void round(int r) {
        byte[] few = new byte[10];
        same("refused", r, 0, refused(few, r % 7, few, 5, 6) * 100 + refused(few, -1 - r % 3, few, 0, 1) * 10 + refused(few, 0, few, 0, -1 - r % 5), 111);
        same("refused", r, 1, refused(few, r % 10, null, 0, 1) * 100 + refused(null, 0, few, 0, 0) * 10 + refused(few, 10, few, 10, 0), 220);
        for (int n = 0; n < 40; n++) {
            move(n, r % 50, r / 50 % 50, r % 2 == 0);
            move(n, 10, 10 + r % 7 - 3, true);
            hashes(n, r);
            there(chars(n, -1), n, -1);
            there(chars(n, r % 41), n, r % 41);
            char[] c = chars(n + 9, n % 3 == 0 ? r % 49 : -1);
            part(c, r % 9, n);
            String s = new String(c);
            find(s, c, c[(r * 5 + n) % c.length], r % 7);
            find(s, c, (char) 5, r % 7);
            find(s, c, (char) (0x100 + c[n]), 0);
            char[] d = c.clone();
            compare(c, d);
            d[r % d.length] ^= 1 << r % 9;
            compare(c, d);
            compare(d, chars(n, -1));
            compare(chars(r % 40, r % 3), c);
            byte[] b = new byte[n + 9];
            for (int i = 0; i < b.length; i++) b[i] = (byte) (33 + i);
            bytes(b, r % 9, n);
            if (n > 0) { b[r % 9 + r % n] = (byte) 0xff; bytes(b, r % 9, n); }
        }
    }
    public static void main(String[] a) {
        for (int r = 0; r < 3000; r++) round(r);
        System.out.println(wrong == 0 ? "as a char at a time" : wrong + " wrong");
    }
}
