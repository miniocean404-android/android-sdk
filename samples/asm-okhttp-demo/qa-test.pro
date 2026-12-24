# 设备测试 APK 调用这一个入口，实际工厂、插桩和运行时仍由 R8 优化。
-keep,allowoptimization class com.miniocean404.sdkdemo.asmokhttp.CaptureApplication {
    public int fetch(java.lang.String,java.lang.String);
}
