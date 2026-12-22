import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.*;
import java.util.regex.Pattern;
import java.util.stream.*;

/**
 * What Java programs do most of the time, a little of each: `Common SECONDS [NAME ...]` runs each
 * for so long and prints, by name, how long one round took of late, in microseconds, and a sum of
 * what it worked out, which is the same whatever ran it.
 */
public class Common {
    interface Work { long run() throws Exception; }
    static final Map<String, Work> ALL = new LinkedHashMap<>();
    static final Random R = new Random(42);
    static final String TEXT = text(4000), WIDE = TEXT.replace('e', '\u0119');
    static final String[] WORDS = TEXT.split(" ");
    static final byte[] BYTES = TEXT.getBytes(StandardCharsets.UTF_8);
    static final int[] INTS = R.ints(4096).toArray();
    static final long[] LONGS = R.longs(2048).toArray();
    static final double[] DOUBLES = R.doubles(4096).toArray();
    static final List<Integer> BOXED = IntStream.of(INTS).boxed().collect(Collectors.toList());

    static String text(int words) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < words; i++) {
            int n = 2 + R.nextInt(8);
            for (int k = 0; k < n; k++) b.append((char) ('a' + R.nextInt(26)));
            b.append(i % 40 == 39 ? '\n' : ' ');
        }
        return b.toString();
    }

    record Person(String name, int age, String city) { }
    enum Kind { SQUARE, CIRCLE, LINE, POINT }
    sealed interface Shape permits Square, Circle, Line { }
    record Square(double side) implements Shape { }
    record Circle(double radius) implements Shape { }
    record Line(double length) implements Shape { }
    static class Node { int key; Node left, right; Node(int k) { key = k; } }
    static class Bad extends Exception { Bad(String m) { super(m); } }
    static class Light extends RuntimeException { Light() { super(null, null, false, false); } }
    static final List<Person> PEOPLE = new ArrayList<>();
    static final Shape[] SHAPES = new Shape[1000];
    static int depth(int n) throws Bad { if (n == 0) throw new Bad("deep"); return depth(n - 1) + 1; }
    static int parse(String s) { try { return Integer.parseInt(s); } catch (NumberFormatException e) { return -1; } }
    static int light(int i) { if (i % 3 == 0) throw new Light(); return i; }
    static long fib(int n) { return n < 2 ? n : fib(n - 1) + fib(n - 2); }

    static {
        for (int i = 0; i < 1000; i++) PEOPLE.add(new Person(WORDS[i], i % 90, WORDS[i % 17]));
        for (int i = 0; i < SHAPES.length; i++) SHAPES[i] = i % 3 == 0 ? new Square(i) : i % 3 == 1 ? new Circle(i) : new Line(i);

        ALL.put("string-equals", () -> { long s = 0; for (int i = 1; i < WORDS.length; i++) if (WORDS[i].equals(WORDS[i - 1])) s++; String a = new String(TEXT.toCharArray()); return s + (a.equals(TEXT) ? 1 : 0); });
        ALL.put("string-hash", () -> { long s = 0; for (int i = 0; i < WORDS.length; i++) s += new String(WORDS[i]).concat("x").hashCode(); return s + TEXT.concat("y").hashCode(); });
        ALL.put("string-compare", () -> { long s = 0; for (int i = 1; i < WORDS.length; i++) s += WORDS[i].compareTo(WORDS[i - 1]); return s; });
        ALL.put("string-search", () -> TEXT.indexOf("zzzz") + TEXT.indexOf('\u00ff') + TEXT.lastIndexOf("qqqq") + (TEXT.contains("yyyyy") ? 1 : 0));
        ALL.put("string-split", () -> { long s = 0; for (String w : TEXT.split(" ")) s += w.length(); return s; });
        ALL.put("string-replace", () -> TEXT.replace("ab", "AB!").length() + TEXT.replace('a', 'b').length() + TEXT.toUpperCase().length());
        ALL.put("string-trim-lines", () -> TEXT.lines().map(String::strip).filter(l -> !l.isBlank()).mapToLong(String::length).sum());
        ALL.put("string-chars", () -> { long s = 0; for (int i = 0; i < TEXT.length(); i++) if (Character.isLetter(TEXT.charAt(i))) s += TEXT.charAt(i); return s; });
        ALL.put("string-wide", () -> { long s = 0; for (int i = 0; i < WIDE.length(); i++) s += WIDE.charAt(i); return s + WIDE.hashCode() * 0 + WIDE.indexOf("zz"); });
        ALL.put("builder", () -> { StringBuilder b = new StringBuilder(); for (int i = 0; i < 2000; i++) b.append(i).append(',').append(WORDS[i]).append(' ').append((char) ('a' + i % 26)); return b.length(); });
        ALL.put("concat", () -> { long s = 0; for (int i = 0; i < 2000; i++) s += ("n" + i + ":" + WORDS[i] + "/" + (i & 7)).length(); return s; });
        ALL.put("format", () -> { long s = 0; for (int i = 0; i < 100; i++) s += String.format("%05d %s %.3f", i, WORDS[i], i / 7.0).length(); return s; });
        ALL.put("parse-numbers", () -> { long s = 0; for (int i = 0; i < 1000; i++) s += Integer.parseInt(Integer.toString(INTS[i])) + (long) Double.parseDouble("" + i + ".25"); return s; });
        ALL.put("utf8", () -> { byte[] b = WIDE.getBytes(StandardCharsets.UTF_8); return new String(b, StandardCharsets.UTF_8).length() + new String(BYTES, StandardCharsets.UTF_8).length() + b.length; });
        ALL.put("regex", () -> Pattern.compile("([a-c]+)x?([d-f])").matcher(TEXT).results().count());

        ALL.put("hashmap-int", () -> { HashMap<Integer, Integer> m = new HashMap<>(); for (int i = 0; i < 4000; i++) m.merge(INTS[i] & 1023, 1, Integer::sum); long s = 0; for (Map.Entry<Integer, Integer> e : m.entrySet()) s += e.getKey() * (long) e.getValue(); return s; });
        ALL.put("hashmap-string", () -> { HashMap<String, Integer> m = new HashMap<>(); for (String w : WORDS) m.put(w, m.getOrDefault(w, 0) + 1); long s = 0; for (int i : m.values()) s += i * i; return s; });
        ALL.put("hashmap-get", new Work() { final HashMap<String, Integer> m = new HashMap<>(); { for (int i = 0; i < WORDS.length; i++) m.put(WORDS[i], i); } public long run() { long s = 0; for (String w : WORDS) s += m.get(w); return s; } });
        ALL.put("treemap", () -> { TreeMap<Integer, Integer> m = new TreeMap<>(); for (int i = 0; i < 1000; i++) m.put(INTS[i], i); long s = 0; for (int k : m.keySet()) s = s * 31 + k; return s; });
        ALL.put("arraylist", () -> { ArrayList<Integer> l = new ArrayList<>(); for (int x : INTS) l.add(x); long s = 0; for (int x : l) s += x; for (int i = 0; i < l.size(); i++) s ^= l.get(i); return s; });
        ALL.put("arraydeque", () -> { ArrayDeque<Integer> d = new ArrayDeque<>(); long s = 0; for (int i = 0; i < 4000; i++) { d.addLast(i); if (i % 3 == 0) s += d.pollFirst(); } return s + d.size(); });
        ALL.put("linkedlist", () -> { LinkedList<Integer> d = new LinkedList<>(); for (int i = 0; i < 3000; i++) d.add(i); long s = 0; for (Iterator<Integer> i = d.iterator(); i.hasNext();) { int x = i.next(); if (x % 2 == 0) i.remove(); else s += x; } return s; });
        ALL.put("priorityqueue", () -> { PriorityQueue<Integer> q = new PriorityQueue<>(); for (int i = 0; i < 1000; i++) q.add(INTS[i]); long s = 0; while (!q.isEmpty()) s = s * 31 + q.poll(); return s; });
        ALL.put("concurrentmap", () -> { ConcurrentHashMap<Integer, Integer> m = new ConcurrentHashMap<>(); for (int i = 0; i < 2000; i++) m.computeIfAbsent(INTS[i] & 511, k -> k * 2); long s = 0; for (int v : m.values()) s += v; return s; });
        ALL.put("enummap", () -> { EnumMap<Kind, Integer> m = new EnumMap<>(Kind.class); Kind[] k = Kind.values(); for (int i = 0; i < 2000; i++) m.merge(k[INTS[i] & 3], 1, Integer::sum); long s = 0; for (Kind x : k) s = s * 31 + m.getOrDefault(x, 0); return s; });
        ALL.put("bitset", () -> { BitSet b = new BitSet(); for (int i = 0; i < 2000; i++) b.set(INTS[i] & 0xffff); long s = b.cardinality(); for (int i = b.nextSetBit(0); i >= 0; i = b.nextSetBit(i + 1)) s += i; return s; });

        ALL.put("sort-ints", () -> { int[] a = INTS.clone(); Arrays.sort(a); return a[100]; });
        ALL.put("sort-objects", () -> { ArrayList<Person> l = new ArrayList<>(PEOPLE); l.sort(Comparator.comparing(Person::city).thenComparing(Person::age).thenComparing(Person::name)); return l.get(500).age; });
        ALL.put("sort-strings", () -> { String[] a = Arrays.copyOf(WORDS, 1000); Arrays.sort(a); return a[10].hashCode(); });
        ALL.put("binary-search", () -> { int[] a = INTS.clone(); Arrays.sort(a); long s = 0; for (int x : INTS) s += Arrays.binarySearch(a, x); return s; });
        ALL.put("arrays", () -> { int[] a = Arrays.copyOf(INTS, INTS.length), b = INTS.clone(); int[] c = new int[4096]; Arrays.fill(c, 7); System.arraycopy(a, 0, c, 100, 3000); return (Arrays.equals(a, b) ? 1 : 0) + Arrays.hashCode(c) + Arrays.mismatch(a, c); });

        ALL.put("stream-ints", () -> IntStream.range(0, 5000).filter(i -> i % 3 == 0).mapToLong(i -> (long) i * i).sum());
        ALL.put("stream-boxed", () -> BOXED.stream().filter(x -> x > 0).map(x -> x / 2).mapToLong(Integer::longValue).sum());
        ALL.put("stream-group", () -> PEOPLE.stream().collect(Collectors.groupingBy(Person::city, Collectors.averagingInt(Person::age))).values().stream().mapToLong(d -> (long) (d * 100)).sum());
        ALL.put("stream-sorted", () -> PEOPLE.stream().sorted(Comparator.comparingInt(Person::age)).map(Person::name).limit(50).collect(Collectors.joining(",")).length());
        ALL.put("stream-flat", () -> IntStream.range(0, 100).boxed().flatMap(i -> Stream.of(i, i + 1, i + 2)).distinct().mapToInt(x -> x).sum());
        ALL.put("optional", () -> { long s = 0; for (int i = 0; i < 3000; i++) s += Optional.of(INTS[i]).filter(x -> x > 0).map(x -> x & 255).orElse(1); return s; });

        ALL.put("switch-pattern", () -> { double s = 0; for (Shape x : SHAPES) s += switch (x) { case Square q -> q.side() * q.side(); case Circle c -> c.radius() * c.radius() * 3; case Line l -> l.length(); }; return (long) s; });
        ALL.put("switch-string", () -> { long s = 0; for (int i = 0; i < 2000; i++) s += switch (WORDS[i % 17]) { case "a" -> 1; case "bcd" -> 2; case "xyz" -> 3; default -> 4; }; return s; });
        ALL.put("switch-enum", () -> { long s = 0; Kind[] k = Kind.values(); for (int i = 0; i < 4000; i++) switch (k[INTS[i] & 3]) { case SQUARE: s += 3; break; case CIRCLE: s ^= 5; break; case LINE: s += i; break; default: s--; } return s; });
        ALL.put("records", () -> { HashSet<Person> h = new HashSet<>(); for (int i = 0; i < 1000; i++) h.add(new Person(WORDS[i % 300], i % 10, "x")); return h.size() + PEOPLE.get(3).toString().length(); });
        ALL.put("instanceof", () -> { long s = 0; Object[] o = {1, "a", 2.0, 'c', 3L}; for (int i = 0; i < 5000; i++) { Object x = o[i % 5]; if (x instanceof Integer n) s += n; else if (x instanceof String t) s += t.length(); else if (x instanceof Number n) s += n.intValue(); else s++; } return s; });
        ALL.put("interfaces", () -> { long s = 0; IntUnaryOperator[] f = {x -> x + 1, x -> x * 3, x -> x ^ 5, x -> x >> 1, x -> -x}; for (int i = 0; i < 5000; i++) s += f[i % 5].applyAsInt(i); return s; });

        ALL.put("throw-light", () -> { long s = 0; for (int i = 0; i < 3000; i++) try { s += light(i); } catch (Light e) { s++; } return s; });
        ALL.put("throw-traced", () -> { long s = 0; for (int i = 0; i < 100; i++) try { s += depth(5); } catch (Bad e) { s += e.getMessage().length(); } return s; });
        ALL.put("parse-fails", () -> { long s = 0; for (int i = 0; i < 100; i++) s += parse(WORDS[i]); return s; });
        ALL.put("finally", () -> { long s = 0; ReentrantLock l = new ReentrantLock(); for (int i = 0; i < 3000; i++) { l.lock(); try { s += i; } finally { l.unlock(); } } return s; });
        ALL.put("synchronized", () -> { StringBuffer b = new StringBuffer(); for (int i = 0; i < 3000; i++) b.append('x'); Hashtable<Integer, Integer> h = new Hashtable<>(); for (int i = 0; i < 1000; i++) h.put(i, i); return b.length() + h.size(); });
        ALL.put("atomic", () -> { AtomicLong a = new AtomicLong(); for (int i = 0; i < 5000; i++) a.addAndGet(i); return a.get(); });

        ALL.put("bigint", () -> { BigInteger x = BigInteger.ONE; for (int i = 1; i < 200; i++) x = x.multiply(BigInteger.valueOf(i)); return x.mod(BigInteger.valueOf(1000003)).longValue() + x.bitLength() + x.multiply(x).bitCount(); });
        ALL.put("bigint-modpow", () -> { BigInteger p = BigInteger.TWO.pow(521).subtract(BigInteger.ONE); return BigInteger.valueOf(12345).modPow(p.subtract(BigInteger.TWO), p).bitCount(); });
        ALL.put("bigdecimal", () -> { BigDecimal s = BigDecimal.ZERO; for (int i = 1; i < 300; i++) s = s.add(new BigDecimal(i).multiply(new BigDecimal("1.07"))); return s.toString().hashCode(); });
        ALL.put("sha256", () -> { byte[] d = java.security.MessageDigest.getInstance("SHA-256").digest(BYTES); return ByteBuffer.wrap(d).getLong(); });
        ALL.put("crc32", () -> { java.util.zip.CRC32 c = new java.util.zip.CRC32(); c.update(BYTES); return c.getValue(); });
        ALL.put("base64", () -> Base64.getDecoder().decode(Base64.getEncoder().encode(BYTES)).length);
        ALL.put("bytebuffer", () -> { ByteBuffer b = ByteBuffer.allocate(16384); for (int i = 0; i < 2000; i++) b.putInt(i).putInt(~i); b.flip(); long s = 0; while (b.hasRemaining()) s += b.getInt(); return s; });
        ALL.put("random", () -> { Random r = new Random(1); long s = 0; for (int i = 0; i < 2000; i++) s += r.nextInt(100); SplittableRandom q = new SplittableRandom(1); for (int i = 0; i < 2000; i++) s += q.nextInt(100); return s; });
        ALL.put("uuid", () -> { long s = 0; for (int i = 0; i < 200; i++) s += UUID.fromString(new UUID(LONGS[i], LONGS[i + 1]).toString()).hashCode(); return s; });

        ALL.put("sum-doubles", () -> { double s = 0; for (double d : DOUBLES) s += d * d; return (long) s; });
        ALL.put("sum-ints", () -> { int s = 0; for (int x : INTS) s += x; return s; });
        ALL.put("matrix", () -> { int n = 40; double[][] a = new double[n][n], b = new double[n][n], c = new double[n][n]; for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) { a[i][j] = i + j; b[i][j] = i - j; } for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) { double s = 0; for (int k = 0; k < n; k++) s += a[i][k] * b[k][j]; c[i][j] = s; } return (long) c[7][9]; });
        ALL.put("math", () -> { double s = 0; for (int i = 1; i < 1000; i++) s += Math.sin(i) * Math.sqrt(i) + Math.pow(i, 0.3) + Math.floorMod(i, 7) + Math.log(i); return (long) (s * 1000); });
        ALL.put("sieve", () -> { boolean[] p = new boolean[8192]; int n = 0; for (int i = 2; i < p.length; i++) { if (p[i]) continue; n++; for (int j = i * 2; j < p.length; j += i) p[j] = true; } return n; });
        ALL.put("fib", () -> fib(20));
        ALL.put("tree", () -> { Node root = new Node(INTS[0]); for (int i = 1; i < 1000; i++) { Node n = root; while (true) { if (INTS[i] < n.key) { if (n.left == null) { n.left = new Node(INTS[i]); break; } n = n.left; } else { if (n.right == null) { n.right = new Node(INTS[i]); break; } n = n.right; } } } long s = 0; ArrayDeque<Node> q = new ArrayDeque<>(); q.push(root); while (!q.isEmpty()) { Node n = q.pop(); s = s * 31 + n.key; if (n.left != null) q.push(n.left); if (n.right != null) q.push(n.right); } return s; });
        ALL.put("reflection", new Work() { final java.lang.reflect.Method m; { try { m = Person.class.getDeclaredMethod("age"); m.setAccessible(true); } catch (Exception e) { throw new Error(e); } } public long run() throws Exception { long s = 0; for (int i = 0; i < 1000; i++) s += (Integer) m.invoke(PEOPLE.get(i)); return s; } });
        ALL.put("iterator-generic", () -> { long s = 0; Iterable<Integer> it = () -> new Iterator<>() { int i = 0; public boolean hasNext() { return i < 3000; } public Integer next() { return i++; } }; for (int x : it) s += x; return s; });
    }

    public static void main(String[] args) throws Exception {
        double seconds = Double.parseDouble(args[0]);
        Set<String> names = args.length > 1 ? new LinkedHashSet<>(Arrays.asList(args).subList(1, args.length)) : ALL.keySet();
        for (String name : names) {
            Work w = ALL.get(name);
            long end = System.nanoTime() + (long) (seconds * 1e9), sum = 0;
            ArrayList<Double> took = new ArrayList<>();
            while (System.nanoTime() < end) {
                long from = System.nanoTime(), n = 0, now;
                do { sum = w.run(); n++; } while ((now = System.nanoTime()) - from < 10_000_000);
                took.add((now - from) / 1000.0 / n);
            }
            List<Double> late = new ArrayList<>(took.subList(took.size() / 2, took.size()));
            Collections.sort(late);
            System.out.printf("%s %.2f %d%n", name, late.get(late.size() / 2), sum);
        }
    }
}
