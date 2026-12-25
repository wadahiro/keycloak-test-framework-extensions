package io.github.wadahiro.keycloak.testframework.clock;

import java.util.ArrayList;
import java.util.List;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/** Redirects the system clock reads of one class to {@link ShiftedClock}. With a null delegate it only looks for them. */
public final class ClockCallRewriter extends ClassVisitor {
    static final String SHIM = "io/github/wadahiro/keycloak/testframework/clock/ShiftedClock";
    private static final String CLOCK = "Ljava/time/Clock;", ZONE = "Ljava/time/ZoneId;";
    private boolean found;
    private final List<Runnable> bridges = new ArrayList<>();
    private String self;
    private boolean itf;

    public ClockCallRewriter(ClassVisitor delegate) { super(Opcodes.ASM9, delegate); }

    /** Whether the visited class reads the system clock. */
    public boolean found() { return found; }

    static String kind(String owner, String name, String desc) {
        if (owner.equals("java/lang/System") && name.equals("currentTimeMillis")) return "millis";
        if (owner.equals("java/time/InstantSource") && name.equals("system") && desc.startsWith("()")) return "instantSource";
        if (owner.equals("java/time/Clock") && (name.equals("systemUTC") || name.equals("systemDefaultZone") || name.equals("system"))) return "clock";
        if (owner.startsWith("java/time/") && name.equals("now")) {
            if (desc.startsWith("()")) return "now";
            if (desc.startsWith("(" + ZONE + ")")) return "nowZone";
        }
        if (owner.equals("java/util/Date") && name.equals("<init>") && desc.equals("()V")) return "date";
        if (owner.equals("java/util/GregorianCalendar") && name.equals("<init>") && desc.equals("()V")) return "gregorian";
        if (owner.equals("java/util/Calendar") && name.equals("getInstance")) return "calendar";
        return null;
    }

    @Override public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
        self = name;
        itf = (access & Opcodes.ACC_INTERFACE) != 0;
        super.visit(version, access, name, signature, superName, interfaces);
    }

    @Override public MethodVisitor visitMethod(int access, String methodName, String methodDesc, String signature, String[] exceptions) {
        return new MethodVisitor(Opcodes.ASM9, super.visitMethod(access, methodName, methodDesc, signature, exceptions)) {
            @Override public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean isInterface) {
                String kind = kind(owner, name, desc);
                if (kind != null) found = true;
                if (kind == null || mv == null) {
                    super.visitMethodInsn(opcode, owner, name, desc, isInterface);
                    return;
                }
                emit(mv, kind, opcode, owner, name, desc, isInterface);
            }

            @Override public void visitInvokeDynamicInsn(String name, String desc, Handle bootstrap, Object... args) {
                // A serializable lambda names its implementation method, so it is left as it is.
                boolean serializable = bootstrap.getName().equals("altMetafactory") && args.length > 3
                        && args[3] instanceof Integer && ((Integer) args[3] & 1) != 0;
                for (int n = 0; !serializable && n < args.length; n++) {
                    if (!(args[n] instanceof Handle)) continue;
                    Handle handle = (Handle) args[n];
                    String kind = kind(handle.getOwner(), handle.getName(), handle.getDesc());
                    if (kind == null) continue;
                    found = true;
                    if (cv == null) continue;
                    // A method reference cannot take extra instructions: point it at a generated static method.
                    String bridge = "kctf$clock$" + bridges.size();
                    boolean constructor = handle.getTag() == Opcodes.H_NEWINVOKESPECIAL;
                    String bridgeDesc = constructor ? "()L" + handle.getOwner() + ";" : handle.getDesc();
                    bridges.add(() -> {
                        MethodVisitor b = cv.visitMethod(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, bridge, bridgeDesc, null, null);
                        b.visitCode();
                        if (constructor) {
                            b.visitTypeInsn(Opcodes.NEW, handle.getOwner());
                            b.visitInsn(Opcodes.DUP);
                        }
                        int slot = 0;
                        for (Type type : Type.getArgumentTypes(handle.getDesc())) {
                            b.visitVarInsn(type.getOpcode(Opcodes.ILOAD), slot);
                            slot += type.getSize();
                        }
                        emit(b, kind, constructor ? Opcodes.INVOKESPECIAL : Opcodes.INVOKESTATIC, handle.getOwner(), handle.getName(), handle.getDesc(), handle.isInterface());
                        b.visitInsn(Type.getReturnType(bridgeDesc).getOpcode(Opcodes.IRETURN));
                        b.visitMaxs(6, slot);
                        b.visitEnd();
                    });
                    args[n] = new Handle(Opcodes.H_INVOKESTATIC, self, bridge, bridgeDesc, itf);
                }
                super.visitInvokeDynamicInsn(name, desc, bootstrap, args);
            }
        };
    }

    @Override public void visitEnd() {
        bridges.forEach(Runnable::run);
        super.visitEnd();
    }

    private static void emit(MethodVisitor mv, String kind, int opcode, String owner, String name, String desc, boolean isInterface) {
        String returns = desc.substring(desc.indexOf(')') + 1);
        switch (kind) {
            case "millis":
                mv.visitMethodInsn(Opcodes.INVOKESTATIC, SHIM, "currentTimeMillis", "()J", false);
                break;
            case "clock":
                mv.visitMethodInsn(Opcodes.INVOKESTATIC, SHIM, name, desc, false);
                break;
            case "instantSource":
                mv.visitMethodInsn(Opcodes.INVOKESTATIC, SHIM, "systemUTC", "()" + CLOCK, false);
                break;
            case "now":
                mv.visitMethodInsn(Opcodes.INVOKESTATIC, SHIM, "systemDefaultZone", "()" + CLOCK, false);
                mv.visitMethodInsn(opcode, owner, "now", "(" + CLOCK + ")" + returns, isInterface);
                break;
            case "nowZone":
                mv.visitMethodInsn(Opcodes.INVOKESTATIC, SHIM, "system", "(" + ZONE + ")" + CLOCK, false);
                mv.visitMethodInsn(opcode, owner, "now", "(" + CLOCK + ")" + returns, isInterface);
                break;
            case "date":
                mv.visitMethodInsn(Opcodes.INVOKESTATIC, SHIM, "currentTimeMillis", "()J", false);
                mv.visitMethodInsn(opcode, owner, "<init>", "(J)V", false);
                break;
            case "gregorian":
                mv.visitInsn(Opcodes.DUP);
                mv.visitMethodInsn(opcode, owner, name, desc, false);
                mv.visitMethodInsn(Opcodes.INVOKESTATIC, SHIM, "shift", "(Ljava/util/Calendar;)V", false);
                break;
            case "calendar":
                mv.visitMethodInsn(opcode, owner, name, desc, isInterface);
                mv.visitMethodInsn(Opcodes.INVOKESTATIC, SHIM, "shifted", "(Ljava/util/Calendar;)Ljava/util/Calendar;", false);
                break;
            default:
                throw new IllegalStateException(kind);
        }
    }
}
