import java.lang.invoke.*;

// Calls by a call site whose target changes, now and then and between threads: what is
// compiled for one target is not used once there is another.
public class Sites {
    static int plus(int a, int b) { return a + b; }
    static int minus(int a, int b) { return a - b; }
    static int times(int a, int b) { return a * b; }
    static final MutableCallSite CHANGED;
    static final VolatileCallSite SEEN;
    static final MethodHandle CHANGED_CALL, SEEN_CALL;
    static final MethodHandle[] TARGETS = new MethodHandle[4];
    static {
        try {
            MethodType t = MethodType.methodType(int.class, int.class, int.class);
            MethodHandles.Lookup l = MethodHandles.lookup();
            TARGETS[0] = l.findStatic(Sites.class, "plus", t);
            TARGETS[1] = l.findStatic(Sites.class, "minus", t);
            TARGETS[2] = l.findStatic(Sites.class, "times", t);
            MethodHandle test = l.findStatic(Sites.class, "small", MethodType.methodType(boolean.class, int.class, int.class));
            TARGETS[3] = MethodHandles.guardWithTest(test, TARGETS[0], TARGETS[2]);
            CHANGED = new MutableCallSite(TARGETS[0]);
            SEEN = new VolatileCallSite(TARGETS[0]);
            CHANGED_CALL = CHANGED.dynamicInvoker();
            SEEN_CALL = SEEN.dynamicInvoker();
        } catch (ReflectiveOperationException e) { throw new ExceptionInInitializerError(e); }
    }
    static boolean small(int a, int b) { return a < b; }
    static int changed(int a, int b) throws Throwable { return (int) CHANGED_CALL.invokeExact(a, b); }
    static int seen(int a, int b) throws Throwable { return (int) SEEN_CALL.invokeExact(a, b); }
    static long run(int n, int from) throws Throwable {
        long s = 0;
        for (int i = 0; i < n; i++) s = s * 31 + changed(i, from) + seen(from, i);
        return s;
    }
    public static void main(String[] args) throws Throwable {
        long s = 0;
        for (int k = 0; k < 24; k++) {
            CHANGED.setTarget(TARGETS[k % 4]);
            SEEN.setTarget(TARGETS[(k + 1) % 4]);
            s = s * 31 + run(20000, k);
        }
        System.out.println("sites " + s);
        // Changed under a loop that is running: it ends when it sees that.
        CHANGED.setTarget(TARGETS[0]);
        Thread t = new Thread(() -> {
            try { Thread.sleep(300); } catch (InterruptedException e) { throw new IllegalStateException(e); }
            CHANGED.setTarget(TARGETS[1]);
            MutableCallSite.syncAll(new MutableCallSite[] {CHANGED});
        });
        t.start();
        long rounds = 0;
        while (changed(5, 3) == 8) rounds++;
        t.join();
        System.out.println("saw it " + (rounds > 0) + " " + changed(5, 3));
    }
}
