package com.miniocean404.sdk.debugkit.gradle;

import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

final class CaptureBytecode extends ClassVisitor {
    private static final String CLIENT = "okhttp3/OkHttpClient";
    private static final String BUILDER = CLIENT + "$Builder";
    private static final String CTOR = "(L" + BUILDER + ";)V";
    private static final String HOOK = "(L" + BUILDER + ";)L" + BUILDER + ";";
    private String caller;

    CaptureBytecode(int api, ClassVisitor next) {
        super(api, next);
    }

    @Override public void visit(int version, int access, String name, String signature, String parent, String[] interfaces) {
        caller = name;
        super.visit(version, access, name, signature, parent, interfaces);
    }

    @Override public MethodVisitor visitMethod(int access, String method, String desc, String signature, String[] exceptions) {
        MethodVisitor next = super.visitMethod(access, method, desc, signature, exceptions);
        if (next == null) return null;
        return new MethodVisitor(api, next) {
            @Override public void visitMethodInsn(int opcode, String owner, String name, String descriptor, boolean itf) {
                if (CLIENT.equals(owner) && "<init>".equals(name)) {
                    if (opcode != Opcodes.INVOKESPECIAL) throw unsupported(owner, name, descriptor);
                    if ("()V".equals(descriptor)) {
                        super.visitTypeInsn(Opcodes.NEW, BUILDER);
                        super.visitInsn(Opcodes.DUP);
                        super.visitMethodInsn(Opcodes.INVOKESPECIAL, BUILDER, "<init>", "()V", false);
                    } else if (!CTOR.equals(descriptor)) {
                        throw unsupported(owner, name, descriptor);
                    }
                    installCapture();
                    super.visitMethodInsn(opcode, owner, name, CTOR, false);
                    return;
                }
                if (BUILDER.equals(owner) && "build".equals(name)) {
                    if (opcode != Opcodes.INVOKEVIRTUAL || !("()L" + CLIENT + ";").equals(descriptor)) {
                        throw unsupported(owner, name, descriptor);
                    }
                    installCapture();
                }
                super.visitMethodInsn(opcode, owner, name, descriptor, itf);
            }

            @Override public void visitInvokeDynamicInsn(String name, String descriptor, Handle bootstrap, Object... arguments) {
                for (Object argument : arguments) {
                    if (argument instanceof Handle handle &&
                            ((CLIENT.equals(handle.getOwner()) && "<init>".equals(handle.getName())) ||
                             (BUILDER.equals(handle.getOwner()) && "build".equals(handle.getName())))) {
                        throw unsupported(handle.getOwner(), handle.getName(), handle.getDesc());
                    }
                }
                super.visitInvokeDynamicInsn(name, descriptor, bootstrap, arguments);
            }

            private void installCapture() {
                super.visitMethodInsn(Opcodes.INVOKESTATIC, "com/miniocean404/sdk/debugkit/okhttp/DebugNetwork",
                        "installCapture", HOOK, false);
            }

            private IllegalStateException unsupported(String owner, String name, String descriptor) {
                return new IllegalStateException("DebugKit capture: " + caller + "." + method + " uses an unsupported OkHttp call "
                        + owner + "." + name + descriptor + ". Use a direct OkHttp 5.5.0 builder.build() call, "
                        + "or exclude this factory and install capture explicitly.");
            }
        };
    }
}
