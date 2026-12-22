import java.util.*;

/**
 * Locks that threads really fight over, so that their objects have monitors: taken again while
 * held, waited on, let go by exceptions, and held by more threads than there are to run them.
 * What is printed does not depend on who won.
 */
public class Monitors {
    int count, twice; long sum;
    final Object other = new Object();
    synchronized void up() { count++; }
    synchronized int again(int x) { twice += x; if (x > 0) { synchronized (this) { return again(x - 1) + 1; } } return 0; }
    void both(int i) { synchronized (this) { synchronized (other) { sum += i; synchronized (this) { sum -= i / 2; } } } }
    synchronized void fails(int i) { count++; if (i % 7 == 0) throw new IllegalStateException(); count++; }

    /** So much and no more, waited for. */
    static class Box {
        final ArrayDeque<Integer> in = new ArrayDeque<>(); final int room;
        Box(int room) { this.room = room; }
        synchronized void put(int x) throws InterruptedException { while (in.size() >= room) wait(); in.add(x); notifyAll(); }
        synchronized int take() throws InterruptedException { while (in.isEmpty()) wait(); int x = in.remove(); notifyAll(); return x; }
    }
    interface Work { void run(int t) throws Exception; }
    static void all(int threads, Work w) throws Exception {
        Thread[] ts = new Thread[threads]; Throwable[] bad = new Throwable[1];
        for (int t = 0; t < threads; t++) { int k = t; ts[t] = new Thread(() -> { try { w.run(k); } catch (Throwable e) { bad[0] = e; } }); }
        for (Thread t : ts) t.start();
        for (Thread t : ts) t.join();
        if (bad[0] != null) throw new AssertionError(bad[0]);
    }

    public static void main(String[] args) throws Exception {
        int n = Integer.parseInt(args[0]);
        for (int threads : new int[]{1, 2, 4, 24}) {
            Monitors m = new Monitors();
            all(threads, t -> { for (int i = 0; i < n; i++) m.up(); });
            if (Thread.holdsLock(m)) throw new AssertionError("kept");
            int ups = m.count;
            all(threads, t -> { for (int i = 0; i < n; i++) { if (m.again(i & 3) != (i & 3)) throw new AssertionError("again"); m.both(i); } });
            all(threads, t -> { int c = 0; for (int i = 0; i < n; i++) try { m.fails(i); } catch (IllegalStateException e) { c++; } if (c != (n + 6) / 7) throw new AssertionError("fails " + c); });
            System.out.println(threads + " threads: " + ups + " " + m.twice + " " + m.sum + " " + m.count);
        }
        for (int room : new int[]{1, 3, 100}) {
            Box b = new Box(room); long[] got = new long[8];
            all(8, t -> { for (int i = 0; i < n / 10; i++) if (t % 2 == 0) b.put(i + t); else got[t] += b.take(); });
            long s = 0; for (long x : got) s += x;
            System.out.println("room " + room + ": " + s + " left " + b.in.size());
        }
    }
}
