package com.miniocean404.sdk.debugkit.gradle;

import static org.junit.Assert.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import okhttp3.OkHttpClient;
import org.junit.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

public class CaptureBytecodeTest {
    static class Factory {
        static OkHttpClient independent() {
            return new OkHttpClient();
        }

        static OkHttpClient custom(OkHttpClient.Builder builder) {
            return builder.build();
        }

        static OkHttpClient constructor(OkHttpClient.Builder builder) {
            return new OkHttpClient(builder);
        }

        static OkHttpClient derived(OkHttpClient client) {
            return client.newBuilder().build();
        }
    }

    static class IndirectFactory {
        static Supplier<OkHttpClient> construct() {
            return OkHttpClient::new;
        }
    }

    @Test public void excludesTakePriorityAndMatchPackageBoundaries() {
        var included = Set.of("example.app");
        var excluded = Set.of("example.app.dns", "example.app.MediaFactory");
        org.junit.Assert.assertTrue(CaptureFactory.includes("example.app.api.Factory", included, excluded));
        org.junit.Assert.assertFalse(CaptureFactory.includes("example.application.Factory", included, excluded));
        org.junit.Assert.assertFalse(CaptureFactory.includes("example.app.dns.Factory", included, excluded));
        org.junit.Assert.assertFalse(CaptureFactory.includes("example.app.MediaFactory$Nested", included, excluded));
    }

    @Test public void reportsUnsupportedMethodReferencesWithCallerAndRemedy() throws Exception {
        try (var bytes = IndirectFactory.class.getResourceAsStream("CaptureBytecodeTest$IndirectFactory.class")) {
            var writer = new org.objectweb.asm.ClassWriter(0);
            var error = org.junit.Assert.assertThrows(IllegalStateException.class,
                    () -> new ClassReader(bytes).accept(new CaptureBytecode(Opcodes.ASM9, writer), 0));
            org.junit.Assert.assertTrue(error.getMessage().contains("IndirectFactory.construct"));
            org.junit.Assert.assertTrue(error.getMessage().contains("exclude"));
        }
    }

    @Test public void transformsRealConstructionPathsAtTheirFinalBuilder() throws Exception {
        List<String> instructions = new ArrayList<>();
        ClassVisitor inspect = new ClassVisitor(Opcodes.ASM9) {
            @Override public MethodVisitor visitMethod(int access, String method, String desc, String sig, String[] exceptions) {
                return new MethodVisitor(api) {
                    @Override public void visitMethodInsn(int opcode, String owner, String name, String descriptor, boolean itf) {
                        if (!method.equals("<init>")) {
                            instructions.add(method + "/" + owner.substring(owner.lastIndexOf('/') + 1) + "." + name + descriptor);
                        }
                    }
                };
            }
        };
        try (var bytes = Factory.class.getResourceAsStream("CaptureBytecodeTest$Factory.class")) {
            new ClassReader(bytes).accept(new CaptureBytecode(Opcodes.ASM9, inspect), 0);
        }
        String hook = "DebugNetwork.installCapture(Lokhttp3/OkHttpClient$Builder;)Lokhttp3/OkHttpClient$Builder;";
        assertEquals(List.of(
                "independent/OkHttpClient$Builder.<init>()V", "independent/" + hook,
                "independent/OkHttpClient.<init>(Lokhttp3/OkHttpClient$Builder;)V",
                "custom/" + hook, "custom/OkHttpClient$Builder.build()Lokhttp3/OkHttpClient;",
                "constructor/" + hook, "constructor/OkHttpClient.<init>(Lokhttp3/OkHttpClient$Builder;)V",
                "derived/OkHttpClient.newBuilder()Lokhttp3/OkHttpClient$Builder;", "derived/" + hook,
                "derived/OkHttpClient$Builder.build()Lokhttp3/OkHttpClient;"
        ), instructions);
    }
}
