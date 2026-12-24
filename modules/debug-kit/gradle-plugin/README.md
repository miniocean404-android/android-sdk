# DebugKit 可选 OkHttp 抓包插件

插件 ID 为 `com.miniocean404.sdk.debugkit.capture`。手动安装 DebugKit 时可以直接调用运行时 API。自动接入需要在应用模块加载插件、开启开关并指定创建客户端的包或类。

## 源码接入

在宿主的 `settings.gradle.kts` 的 `pluginManagement` 中加入独立构建。以下路径适用于 SDK 的 `samples/`：

```kotlin
pluginManagement {
    includeBuild("../modules/debug-kit/gradle-plugin")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
```

应用模块的 `plugins` 中添加 `id("com.miniocean404.sdk.debugkit.capture")`，并配置调用范围：

```kotlin
debugKitCapture {
    enabled.set(true)
    buildTypes.set(setOf("debug", "qa"))
    includePackages.add("example.app.clients")
    excludePackages.addAll("example.app.clients.MediaFactory", "example.app.clients.dns")
}

dependencies {
    debugImplementation("com.miniocean404.sdk:debug-kit-okhttp:$sdkVersion")
    add("qaImplementation", "com.miniocean404.sdk:debug-kit-okhttp:$sdkVersion")
}
```

`sdkVersion` 使用宿主选定的 SDK 版本。没有 QA 的宿主可以去掉对应依赖。将同一仓库作为 composite build 接入的方式见 SDK 根目录和 samples 接入说明。关闭开关只会停用 ASM；需要默认完全免插件的宿主应同时省去插件声明和 `includeBuild`。

## 制品接入

从 SDK 根目录分别发布 SDK 运行时和本插件。独立插件的本地发布命令为：

```powershell
.\gradlew.bat -p modules/debug-kit/gradle-plugin publishAllPublicationsToSdkRepository "-PsdkVersion=0.1.0-SNAPSHOT" "-PsdkRepository=D:/sdk-maven"
```

在宿主 `pluginManagement.repositories` 中添加 `maven { url = uri("D:/sdk-maven") }`。应用插件声明改为 `id("com.miniocean404.sdk.debugkit.capture") version "0.1.0-SNAPSHOT"`。仓库内容过滤需要同时允许以下坐标：

- 标记 POM 为 `com.miniocean404.sdk.debugkit.capture:com.miniocean404.sdk.debugkit.capture.gradle.plugin:<版本>`。
- 实现 JAR 为 `com.miniocean404.sdk:debug-kit-gradle-plugin:<版本>`。
- 应用的依赖仓库还需提供 `com.miniocean404.sdk:debug-kit-okhttp:<版本>` 及其传递依赖。

## 覆盖与诊断

包名按完整段匹配，类名包含其嵌套类，排除优先。选择创建客户端的调用者，范围可以跨 Android 应用与依赖模块。OkHttp 和 DebugKit 自身始终排除。仅允许名为 `debug`、`qa` 的构建类型；可缩小到其中一个。每个启用变体打印匹配范围及抓包能力。Release 不注册变换，插件不向任何运行时配置添加依赖。

已检查 OkHttp Android 5.5.0 的 `OkHttpClient()`、`OkHttpClient(Builder)`、`Builder.build(): OkHttpClient` 签名。无参构造器内部委托给新建的 Builder。ASM 在上述调用进入最终构建之前调用 `DebugNetwork.installCapture(builder)`。派生或显式接入的 Builder 保留原有记录器、Mock 配置和业务拦截器顺序。排除调用点不会清除 Builder 已有的拦截器。

由插件单独接入的客户端只支持抓包。需要 Mock、鉴权隔离或受管重定向时使用显式网络工厂。对于播放器、DNS、后台任务等客户端，选择各自的工厂包或类；同一处调用创建多类客户端时应使用显式接入。反射、WebView、Cronet 及 Native 请求超出覆盖范围。

插件会拒绝不支持的 OkHttp 版本；遇到不能转换的构造或 build 签名、直接指向这些方法的 `invokedynamic` 方法引用时，会报告调用者和修正方式。可将方法引用改写为直接 Builder 调用，或排除该工厂并手动接入。QA 的 R8 处理直接的静态调用，接入方须将对应运行时加入 QA 依赖。

独立插件测试可从 SDK 根目录运行 `.\gradlew.bat -p modules/debug-kit/gradle-plugin test`。Android 端还需在真实的 source、binary 消费工程内执行 Debug 与混淆 QA 抓包及 Release 隔离验收。
