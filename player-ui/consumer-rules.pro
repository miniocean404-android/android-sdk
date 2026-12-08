
# Android 布局按 XML 类名构造弹幕 View。
-keep class com.miniocean404.sdk.player.ui.danmu.PlayerDanmakuView {
    public <init>(android.content.Context, android.util.AttributeSet);
}

# Cling 从类型表取标头类，用反射调用其无参构造器。
-keep,allowobfuscation class org.fourthline.cling.model.message.header.** extends org.fourthline.cling.model.message.header.UpnpHeader {
    public <init>();
}
-keep,allowobfuscation class org.fourthline.cling.support.model.dlna.message.header.** extends org.fourthline.cling.support.model.dlna.message.header.DLNAHeader {
    public <init>();
}
-keep,allowobfuscation class org.fourthline.cling.support.model.dlna.* extends org.fourthline.cling.support.model.dlna.DLNAAttribute {
    public <init>();
}

# Cling 同时携带未在 Android 使用的桌面、Servlet 与 Jetty 实现。
-dontwarn com.sun.net.httpserver.**
-dontwarn java.awt.**
-dontwarn javax.enterprise.**
-dontwarn javax.servlet.**
-dontwarn javax.swing.**
-dontwarn org.eclipse.jetty.**
-dontwarn sun.net.www.protocol.http.**
