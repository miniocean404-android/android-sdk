# 通用工具（`:shared:utils`）

存放可由多个 Android 应用复用的通用函数和类。工具标识、分类、入口注册等产品规则由宿主维护。可复用的 Compose 界面放在[共享组件](../components/README.md)。

当前模块尚无工具实现，宿主无需引入。SDK 内部项目路径为 `:shared:utils`，对外发布坐标为 `com.miniocean404.sdk:utils`。

```powershell
.\gradlew.bat :shared:utils:assembleDebug :shared:utils:lintDebug
```
