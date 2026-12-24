package com.miniocean404.sdk.debugkit.gradle;

import com.android.build.api.instrumentation.AsmClassVisitorFactory;
import com.android.build.api.instrumentation.ClassContext;
import com.android.build.api.instrumentation.ClassData;
import com.android.build.api.instrumentation.InstrumentationParameters;
import java.util.Set;
import org.gradle.api.provider.SetProperty;
import org.gradle.api.tasks.Input;
import org.objectweb.asm.ClassVisitor;

public abstract class CaptureFactory implements AsmClassVisitorFactory<CaptureFactory.Packages> {
    public interface Packages extends InstrumentationParameters {
        @Input SetProperty<String> getIncluded();
        @Input SetProperty<String> getExcluded();
    }

    @Override public boolean isInstrumentable(ClassData data) {
        String name = data.getClassName();
        Packages packages = getParameters().get();
        return includes(name, packages.getIncluded().get(), packages.getExcluded().get());
    }

    static boolean includes(String name, Set<String> included, Set<String> excluded) {
        return !name.startsWith("okhttp3.") && !name.startsWith("com.miniocean404.sdk.debugkit.")
                && included.stream().anyMatch(prefix -> matches(name, prefix))
                && excluded.stream().noneMatch(prefix -> matches(name, prefix));
    }

    private static boolean matches(String name, String prefix) {
        return name.equals(prefix) || name.startsWith(prefix + ".") || name.startsWith(prefix + "$");
    }

    @Override public ClassVisitor createClassVisitor(ClassContext context, ClassVisitor next) {
        return new CaptureBytecode(getInstrumentationContext().getApiVersion().get(), next);
    }
}
