# 设备测试 APK 仅通过宿主的这两个方法使用混淆后的工厂与记录器。
-keep,allowoptimization class com.miniocean404.sdkdemo.customokhttp.DiagnosticApplication {
    public java.lang.String fetch(java.lang.String);
    public int recordCount();
}
