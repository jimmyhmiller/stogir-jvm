import java.lang.ref.*;

// What a Reference refers to, and whether an object is of a class, asked of in place.
public class Refers {
    static final ThreadLocal<String> LOCAL = new ThreadLocal<>();
    static <T> boolean refers(Reference<T> r, T o) { return r.refersTo(o); }
    static boolean is(Class<?> c, Object o) { return c.isInstance(o); }
    static final Class<?> NUMBER = Number.class, STRING = String.class, LIST = java.util.List.class, INTS = int[].class, INT = int.class;
    static int known(Object o) {
        return (NUMBER.isInstance(o) ? 1 : 0) + (STRING.isInstance(o) ? 2 : 0) + (LIST.isInstance(o) ? 4 : 0) + (INTS.isInstance(o) ? 8 : 0) + (INT.isInstance(o) ? 16 : 0);
    }
    public static void main(String[] args) {
        Object x = new Object(), y = new Object();
        ReferenceQueue<Object> q = new ReferenceQueue<>();
        Reference<Object> weak = new WeakReference<>(x), none = new WeakReference<>(null), phantom = new PhantomReference<>(x, q), soft = new SoftReference<>(y);
        LOCAL.set("here");
        Object[] all = {1, 2.5, "s", new java.util.ArrayList<Object>(), new int[1], null, x};
        long sum = 0;
        for (int i = 0; i < 100000; i++) {
            Object o = (i & 1) == 0 ? x : y;
            sum = sum * 31 + (refers(weak, o) ? 1 : 0) + (refers(phantom, o) ? 2 : 0) + (refers(soft, o) ? 4 : 0) + (refers(none, null) ? 8 : 0) + (refers(none, o) ? 16 : 0) + (refers(weak, null) ? 32 : 0);
            sum += LOCAL.get().length();
            Object p = all[i % all.length];
            sum = sum * 31 + known(p) + (is(Number.class, p) ? 1 : 0) + (is(java.util.List.class, p) ? 2 : 0) + (is(int.class, p) ? 4 : 0);
        }
        System.out.println("refers " + sum + " " + (x != y));
    }
}
