import java.lang.invoke.*;
import jdk.internal.org.objectweb.asm.*;
import static jdk.internal.org.objectweb.asm.Opcodes.*;

// Loops as compilers other than javac write them, their test below what is done: the way
// back goes to what is done, so that is where the interpreter is taken over from, though it
// is not where the loop is entered from above. And loops entered at two places.
public class Below {
    // s = 31 s + i, for each i below n.
    static void round(MethodVisitor m, int s, int i) {
        m.visitVarInsn(ILOAD, s); m.visitIntInsn(BIPUSH, 31); m.visitInsn(IMUL); m.visitVarInsn(ILOAD, i); m.visitInsn(IADD); m.visitVarInsn(ISTORE, s);
    }
    static void set(MethodVisitor m, int v, int x) { m.visitInsn(ICONST_0 + x); m.visitVarInsn(ISTORE, v); }
    static void less(MethodVisitor m, int i, int n, Label to) { m.visitVarInsn(ILOAD, i); m.visitVarInsn(ILOAD, n); m.visitJumpInsn(IF_ICMPLT, to); }

    static void one(MethodVisitor m) {
        Label body = new Label(), test = new Label();
        set(m, 1, 0); set(m, 2, 1);
        m.visitJumpInsn(GOTO, test);
        m.visitLabel(body); round(m, 2, 1); m.visitIincInsn(1, 1);
        m.visitLabel(test); less(m, 1, 0, body);
        m.visitVarInsn(ILOAD, 2); m.visitInsn(IRETURN);
    }
    static void nested(MethodVisitor m) {
        Label outer = new Label(), outerTest = new Label(), inner = new Label(), innerTest = new Label();
        set(m, 1, 0); set(m, 2, 1);
        m.visitJumpInsn(GOTO, outerTest);
        m.visitLabel(outer); set(m, 3, 0);
        m.visitJumpInsn(GOTO, innerTest);
        m.visitLabel(inner); round(m, 2, 3); round(m, 2, 1); m.visitIincInsn(3, 1);
        m.visitLabel(innerTest); less(m, 3, 1, inner);
        m.visitIincInsn(1, 1);
        m.visitLabel(outerTest); less(m, 1, 0, outer);
        m.visitVarInsn(ILOAD, 2); m.visitInsn(IRETURN);
    }
    // Come to in the middle if n is odd.
    static void middle(MethodVisitor m) {
        Label top = new Label(), mid = new Label();
        set(m, 1, 0); set(m, 2, 1);
        m.visitVarInsn(ILOAD, 0); m.visitInsn(ICONST_1); m.visitInsn(IAND); m.visitJumpInsn(IFNE, mid);
        m.visitLabel(top); round(m, 2, 1);
        m.visitLabel(mid); m.visitIincInsn(1, 1); round(m, 2, 0); less(m, 1, 0, top);
        m.visitVarInsn(ILOAD, 2); m.visitInsn(IRETURN);
    }

    interface Writer { void write(MethodVisitor m); }
    static void method(ClassWriter w, String name, Writer body) {
        MethodVisitor m = w.visitMethod(ACC_PUBLIC | ACC_STATIC, name, "(I)I", null, null);
        m.visitCode(); body.write(m); m.visitMaxs(0, 0); m.visitEnd();
    }

    public static void main(String[] args) throws Throwable {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        w.visit(V17, ACC_PUBLIC, "Written", null, "java/lang/Object", null);
        method(w, "one", Below::one); method(w, "nested", Below::nested); method(w, "middle", Below::middle);
        w.visitEnd();
        Class<?> c = MethodHandles.lookup().defineClass(w.toByteArray());
        MethodType t = MethodType.methodType(int.class, int.class);
        for (String name : new String[] {"one", "nested", "middle"}) {
            MethodHandle h = MethodHandles.lookup().findStatic(c, name, t);
            int big = name.equals("nested") ? 5000 : 20_000_000;
            // Taken over in the loop, then compiled from the beginning, then both again.
            System.out.println(name + " " + (int) h.invokeExact(big) + " " + (int) h.invokeExact(big + 1));
            int s = 0;
            for (int i = 0; i < 40000; i++) s = s * 31 + (int) h.invokeExact(i % 40);
            System.out.println(name + " " + s + " " + (int) h.invokeExact(big) + " " + (int) h.invokeExact(big + 1));
        }
    }
}
