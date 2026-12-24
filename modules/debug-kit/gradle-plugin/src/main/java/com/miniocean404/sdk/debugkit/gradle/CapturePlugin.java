package com.miniocean404.sdk.debugkit.gradle;

import com.android.build.api.instrumentation.FramesComputationMode;
import com.android.build.api.instrumentation.InstrumentationScope;
import com.android.build.api.variant.ApplicationAndroidComponentsExtension;
import com.android.build.api.variant.ApplicationVariant;
import java.util.Set;
import java.util.stream.Stream;
import javax.lang.model.SourceVersion;
import kotlin.Unit;
import org.gradle.api.Action;
import org.gradle.api.GradleException;
import org.gradle.api.Plugin;
import org.gradle.api.Project;

public final class CapturePlugin implements Plugin<Project> {
    private static final Set<String> DIAGNOSTIC_TYPES = Set.of("debug", "qa");

    @Override public void apply(Project project) {
        CaptureExtension options = project.getExtensions().create("debugKitCapture", CaptureExtension.class);
        options.getEnabled().convention(false);
        options.getBuildTypes().convention(DIAGNOSTIC_TYPES);
        options.getIncludePackages().convention(Set.of());
        options.getExcludePackages().convention(Set.of());
        project.getPluginManager().withPlugin("com.android.application", ignored -> {
            var android = project.getExtensions().getByType(ApplicationAndroidComponentsExtension.class);
            android.onVariants(android.selector().all(), (Action<ApplicationVariant>) variant -> {
                if (!options.getEnabled().get()) return;
                var types = options.getBuildTypes().get();
                if (!DIAGNOSTIC_TYPES.containsAll(types)) {
                    throw new GradleException("DebugKit capture buildTypes only accepts debug and qa: " + types);
                }
                if (!types.contains(variant.getBuildType())) return;
                var included = options.getIncludePackages().get();
                var excluded = options.getExcludePackages().get();
                if (included.isEmpty() || Stream.concat(included.stream(), excluded.stream()).anyMatch(p -> !SourceVersion.isName(p))) {
                    throw new GradleException("DebugKit capture requires includePackages. Use dotted package or class names without wildcards.");
                }

                variant.getRuntimeConfiguration().getResolutionStrategy().componentSelection(rules -> rules.all(selection -> {
                    var id = selection.getCandidate();
                    if ("com.squareup.okhttp3".equals(id.getGroup())
                            && Set.of("okhttp", "okhttp-android", "okhttp-jvm").contains(id.getModule())
                            && !"5.5.0".equals(id.getVersion())) {
                        selection.reject("DebugKit ASM supports OkHttp 5.5.0. Disable capture instrumentation or align the dependency.");
                    }
                }));
                var instrumentation = variant.getInstrumentation();
                instrumentation.transformClassesWith(CaptureFactory.class, InstrumentationScope.ALL, params -> {
                    params.getIncluded().set(included);
                    params.getExcluded().set(excluded);
                    return Unit.INSTANCE;
                });
                instrumentation.setAsmFramesComputationMode(FramesComputationMode.COMPUTE_FRAMES_FOR_INSTRUMENTED_METHODS);
                project.getLogger().lifecycle("DebugKit {}: capture only, include={}, exclude={}. "
                        + "Automatic capture does not install Mock or manage authorization.", variant.getName(), included, excluded);
            });
        });
    }
}
