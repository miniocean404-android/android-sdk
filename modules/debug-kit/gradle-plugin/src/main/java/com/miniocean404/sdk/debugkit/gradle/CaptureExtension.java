package com.miniocean404.sdk.debugkit.gradle;

import org.gradle.api.provider.Property;
import org.gradle.api.provider.SetProperty;

public interface CaptureExtension {
    Property<Boolean> getEnabled();
    SetProperty<String> getBuildTypes();
    SetProperty<String> getIncludePackages();
    SetProperty<String> getExcludePackages();
}
