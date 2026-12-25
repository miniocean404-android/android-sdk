# DebugKit 手机端验收

范围为 [技术规格](spec.md) 及 01–27。28–30 保留原排期，首版不包含电脑服务、静态页面或配对入口。SDK 和 mini-tool 的初版已合入各自的 `main`。以下按实际用户流程合并证据，工单引用同一结果。

## 合入后的界面与行为复核

本轮使用两个 main 工作区及本地 SDK 源码。证据保存在 本机的 `build/dk/review/` 目录。其中的 `index.html` 包含修改前的 DebugKit、mini-tool「全部工具」及修改后的独立目录。

- SDK JVM 测试通过 28 项，核心 8 项、环境 8 项、OkHttp 12 项。分块响应在关闭、重开抓包后不回写旧请求。四个模块 Lint 无错误，SystemWindow.kt 保留 InlinedApi 和 RtlHardcoded 两条警告。
- API 24 的环境与交接恢复 3 项、历史记录 1 项通过。主记录损坏阻止业务启动，备份失败单独提示。测试见 `green24c-*-after.tests`。未选中的测试 SN 不再阻断环境预览，SN 仍需脱敏。
- API 24 的 UI 首轮 20/21 通过。单独复现了结束编辑后输入框重新获得焦点的问题。将焦点移至面板后，同一用例与其他相关用例 7/7 通过。复用未受影响的用例，合计覆盖 21 项。见 `green24c.tests`、`panel24.tests` 和 `focus24d.tests`。
- API 35 首轮验证窄屏、手机、中宽和宽屏分别呈现 1、2、3、4 列，并验证深色模式。详见 本地 `shots/r1-size/sizes.txt`。分屏、真实折叠屏和指定 ROM 仍待验证。
- 最终版使用 `hostLatest.out` 对应的 x86_64 调试包。API 35 上 本地 `shots/r2/` 的 18 张截图 覆盖宿主参照、目录、布局、搜索、分类及六个工具。诊断分类仅显示日志和抓包，清除分类后其余工具恢复。环境页按宿主实际能力显示未接入，未替换第三方身份。
- 首次运行 TmdbCaptureTest 时，系统以启动 ANR 结束了测试进程。未修改代码或测试包，同一模拟器重跑 1/1 通过，见 `host35c-capture.tests` 和 `host35c-retry.tests`。面板中打开本地 HTTPS 204 记录，系统返回后核对原记录 ID。首次启动超时的根因未确定。
- 低内存时停止本轮构建或模拟器，恢复后续跑。其他进程占用期间可用物理内存曾低于 512 MiB，未能全程保持预留。已移除本轮独立模拟器目录和临时代码副本。
- mini-tool 最终单测 5/5 通过，`:app:lintDebug` 为 0 个错误、262 个警告和 146 个提示，未指向本轮修改的 BusinessApplication.kt。见 `hostLintEnd.out`。两仓库改动文件 ktlint 与 `git diff --check` 均通过。本轮验证使用本地源码，未覆盖远端 CI。

手机端 27 张工单共 120 条验收条件，104 条已通过，16 条保留待验证。18 张已解决，02、06–10、17、22 和 27 保留 `ready-for-human`。每张工单的未勾选项列出具体范围。当前未达到全部真机放行条件。

## 验收环境

- Windows，JDK 21，Gradle 9.8.2，AGP 9.5.0-alpha03，Kotlin 2.4.21，OkHttp 5.5.0，MMKV 2.4.2。
- Android 15 / API 35，Google APIs x86_64 模拟器。设备用例串行。验收记录中的 `build/dk/` 是 SDK 本机输出，未提交 APK、截图、Gradle 缓存或设备数据。
- Android 7.0 / API 24，Google APIs x86_64 独立模拟器。分别检查旧版系统窗口和宿主完整工具流程。
- mini-tool 未提供自有业务服务映射、业务 SN 来源及签名实现。按用户确认显示未接入。第三方 TMDB 仅接入诊断，不能更改第三方服务身份。样例通过进程内回环服务验证目标地址、SN、注册和签名，保留 TLS 验证。
- 首轮 SDK 代码提交为 `99876a46e74c44e525f5bc19f53eb8b9aeacdfee`，宿主最终配对 `409eae2d64aac04a11797797ac41aa747ce2f031`。两个版本的变更限于调试浮标、恢复提示和测试样例，不含宿主正式包使用的 SDK 模块。仅在本机检出、构建和生成 Maven 制品，未更新远端和 CI。

## 构建和测试

| 范围 | 实测结果 | 本机记录 |
| --- | --- | --- |
| SDK 基础设施、DebugKit、统一网络工厂 | 45 项 JVM 测试通过，含 network 的 Debug 和 Release。无跳过。 | `verify10.out` 和各模块 JUnit XML |
| mini-tool 源码联调 | Debug 和 AndroidTest APK 构建通过。app、shared:biz、feature:settings 共 10 项测试通过。 | `host02.out` |
| mini-tool 固定版本 | 两次分别用 `gradle/android-sdk.commit` 指向的干净 SDK 检出运行 `:app:assembleDebug :app:assembleDebugAndroidTest`，均通过。最终 615 项任务，包含新增的宿主 HTTPS 测试。核对检出无改动后已清理临时工作树。 | `hostClean.out`、`hostClean2.out` |
| 自建工厂、ASM | 自建工厂 JVM 1 项、ASM 字节码 3 项通过。首轮同批的统一工厂样例因依赖解析失败，后续独立重建通过。两种安装方式在 API 35 各通过 1 项真实请求测试，覆盖显式、独立、派生、排除和去重。 | ClientFactoryTest 和 CaptureBytecodeTest 的 JUnit XML、`sample05.err`、`sample06.out` 至 `sample08.out`、`plugin01.out`、`okhttp-api.txt`、`dev6-debug-com.*.test.txt` |
| Room、历史资源、MMKV 和抓包 | 3 项存储、7 项环境、4 项抓包设备测试通过，包含真实数据库重开、历史 HTTP 缓存隔离、交接损坏与显式恢复、未提交版本隔离、迁移脱敏和清理中断。 | `dev5-com.*.test.txt` |
| 统一工厂样例 | 未压缩 Release 通过依赖、Manifest、权限、DEX、资源与 assets 检查。 | `sample06.out`、`release-sample06.txt` |
| 源码依赖 | mini-tool 的 QA 编译只选中 network 的 debugApiElements，运行只选中 debugRuntimeElements。Release 运行只选中 releaseRuntimeElements。 | `host03.out` |
| 宿主关闭压缩 | 源码模式构建及 Release Lint 通过。arm64-v8a、armeabi-v7a 和 x86_64 三个新 APK 均通过正式包隔离扫描。 | `hostFast3.out`、`release-hostFast3.txt` |
| 宿主正常压缩 | 二进制模式 R8、Release Lint 和组装通过。同样三个 ABI 逐个扫描通过。R8 映射中未发现 DebugKit 和旧检查器标记。两种配置都是本地未签名正式包，未发布。 | `minHost.out`、`release-minHost.txt` |
| 宿主混淆 QA | 二进制接入执行 R8、QA Lint 和组装，arm64-v8a、armeabi-v7a、x86_64 三个 QA APK 构建通过。 | `minQa.out` |
| SDK Lint 和格式 | 基础设施、网络与 DebugKit 共 8 个模块 Debug Lint 通过。最终重检环境与 UI 后，剩余两条警告均在 SystemWindow.kt。窗口类型按 API 26 分支，屏幕物理坐标以左上角为原点。SDK 和宿主变更的 Kotlin 文件通过 ktlint。 | `sdklint.out`、`publish02.out`、`kcheck5.out`、`kcheck6.out`、`kcheck11.out`、`hostkt4.out` |
| 最终 SDK | 从配对提交干净构建 `0.1.0-debugkit2`，892 项任务成功，回执含 64 项 SHA-256。相对首轮，环境和 UI 两个调试 AAR 有修正。另两个 AAR 的内容差异仅为 components 许可证和 media-editor-core 路径 XML 的换行。正式变体复用首轮 APK 扫描，未重新生成正式包。 | `publish02.out`、`maven2/sdk-publication.properties` |
| SDK 本机制品 | 版本 `0.1.0-debugkit1`，21 个模块，22 份 AAR、21 份 POM 和 21 份 Gradle 模块元数据。network 发布独立的 Debug、Release 两份 AAR。另有可选插件标记和实现 JAR。 | `publish01.out`、`plugin01.out`、`maven/sdk-publication.properties` |
| 宿主二进制接入 | 两版均完成 Debug 和设备测试包组装。Debug、QA、Release 运行与设备测试编译分别解析 21、21、16、17 份 SDK AAR，每版 75 次解析的文件与各自回执 SHA-256 一致。QA 编译和运行仅选 Debug 网络组件，Release 仅选 Release 网络组件。两个诊断变体各含 4 个 DebugKit 库，Release 不含。 | `binHost.out`、`binHost2.out` |
| 二进制样例 QA | 统一、自建、ASM 三个混淆 QA 及对应测试 APK 和自建工厂 JVM 用例通过。首次 R8 报告测试 TLS 依赖的编译期注解缺失，Lint 拒绝回环域名未明确子域。仅测试包按 R8 建议排除该不可见注解告警，诊断回环域名显式不含子域。 | `binQa.err`、`binQa2.out` |
| 混淆 QA 设备验证 | 自建和 ASM 各 1 项真实请求，统一工厂 4 项面板、注册、身份与独立进程用例均通过。三个样例按测试字节码生成保留规则，诊断清单声明可选 android.test.base。面板用例退出前恢复原状态。 | `binQa4.out`、`binQa5.out`、`dev11-qa-com.*okhttp.test.txt`、`dev12-qa-com.*bootstrap.test.txt` |
| 样例正式包 | 自建和 ASM 关闭压缩，统一工厂开启压缩。三个 APK 分别按对应运行时依赖报告检查通过。插件关闭时统一工厂 Debug 与测试 APK 也能独立构建。 | `minSamples.out`、`release-minSamples.txt`、`demoLate2.out` |
| 界面对照 | API 35 打开宿主第三个底栏和调试目录。两者都是标题在上、图标在下的双列卡片。调试面板使用自己的搜索、分类、布局切换和详情导航。已核对宿主缺少业务预设、SN 和签名时的说明。 | `dev7-debug-all.png`、`dev7-debug-catalog.tool.environment.png`、`dev7-debug-host-environment.png` |
| 系统浮窗 | API 24 的 TYPE_PHONE、API 35 的 TYPE_APPLICATION_OVERLAY 均在真实窗口中验证了显示在业务 Dialog 上方、半屏外触控。 | `dev24-com.*ui.test.txt`、`dev8-com.*ui.test.txt` 中的 SystemWindowTest |
| 宿主 Debug Lint | 最终二进制构建及 Lint 共 335 项任务成功。两轮均为 0 错误、185 个警告、13 个提示。首轮有 3 次依赖升级建议生成失败，复验未再出现。最终报告没有指向 TmdbCaptureTest 或应用启动类的问题。 | `hostLint.err`、`binHost2.out`、mini-tool 的 `app/build/reports/lint-results-debug.txt` |
| 宿主业务 | API 24 运行 ToolHubJourneyTest 搜索、打开、最近使用和列表切换通过。API 35 宿主页面与面板可操作，但同一 instrumentation 在首页显示后多次设备离线，换用独立启动和关闭 Vulkan 仍未完成，未取得应用崩溃栈。 | `dev24-host.txt`、`devHost2-events.txt` |
| 宿主抓包去重 | API 35 独立模拟器安装最终二进制接入的 Debug 和 AndroidTest 包。TmdbCaptureTest 调用宿主实际 TMDB 工厂访问本地 HTTPS，目标保持不变，服务端收到 1 次请求，当前分区对应 1 条记录，状态码 204。测试证书和服务仅进入测试包。媒体、弹幕、DNS 按配置和调用链复核，未实测第三方在线播放。 | `devHostCapture-host.txt` |

### 缺陷复核

- 修正派生客户端追加拦截器绕开目标核对、Hilt 路径漏传签名、媒体响应延迟读取失败未更新抓包结果。修正前分别见 `derived-red.txt`、`hilt-red.txt`、`media-red.txt`，同组测试修正后纳入 `verify10.out`。
- API 35 首轮 UI 共 19 项，18 项通过，浮标拖动未吸附。修正首帧和系统边缘手势冲突，用屏幕触点计算拖动位置，测试宿主在重建时恢复业务内容。复测 BadgeTest 3 项全部通过，覆盖拖动后业务按钮点击、页面重建与旋转、临时隐藏和独立 Dialog。与首轮去重后 19 项均有通过记录。见 `dev8-com.*ui.test.txt`、`dev13-com.*ui.test.txt` 和 `dev13.mp4`。
- 独立业务 Dialog 高于应用内角标，关闭 Dialog 后才能点击角标。系统窗口模式单独检查覆盖普通 Dialog 的行为。受保护窗口不在保证范围内。
- 旧抓包文件导入失败会保留原件，提供隔离后重启和稍后重试。抓包历史、业务资源和调试配置分开管理。清理只处理已登记且确认可停写的资源。
- 在 `dev8` 和 `dev12` 两次首次写入失败实测之间，修正恢复页前景色和操作名称。新版明确提示保存初始环境配置失败，显式重试后从 PID 3447 切换为 3690，首请求通过。见 `dev12-debug-first-write.png` 和 `dev12-debug-initial-registration.txt`。

### 正式包检查方法

对同一次构建的 `releaseRuntimeClasspath`、APK 和 SHA-256 运行 [Test-DebugKitRelease.ps1](../../scripts/Test-DebugKitRelease.ps1)。检查合并 Manifest、权限、DEX、资源和 assets，额外扫描回环测试地址、测试身份、样例签名材料、旧检查器、启动组件、Mock、重启和历史文件标记。mini-tool 因业务通知保留 `POST_NOTIFICATIONS`，未豁免悬浮窗权限。结合代码审查核对 Release 源集不加载调试 MMKV、不安装调试插件或调用调试入口。

### 实际重启与首请求

`dev6-debug-states.txt` 记录了三次页面确认后的真实进程切换。测试先核对页面 PID 与系统 PID，再执行冷启动注册断言。每次断言都校验业务快照、Room 分区、设备注册参数、SN 请求头、签名及回环服务器请求次数。默认启动加三次切换全部通过。

| 切换目标 | 确认前 PID | 自动启动 PID | 分区摘要前缀 |
| --- | ---: | ---: | --- |
| 测试 HTTPS A | 4506 | 4675 | `ad84dbdba9cb` |
| 正式 | 4790 | 4948 | `4b6c3a7653aa` |
| 测试 HTTPS A | 5057 | 5216 | `ad84dbdba9cb` |

两次相邻切换间运行 instrumentation，测试框架会结束目标进程，因此下一次操作前 PID 会再次改变。回到正式和测试 A 时均复用相应原分区。

`dev8-debug-states.txt` 记录了独立安装的另一条流程。仅在新装调试样例内用空目录占用 MMKV 的版本文件路径，启动被阻止，没有打开业务分区。移除本次创建的空目录后，在恢复页点击重试，再连续操作协议、身份和模式。下表每一步都核对了新 PID、目标 URL、分区及注册请求。

| 操作 | 确认前 PID | 新 PID | 分区摘要前缀 |
| --- | ---: | ---: | --- |
| 首次写入失败后重试，恢复正式 | 4120 | 4404 | `4b6c3a7653aa` |
| 测试 HTTPS A | 4514 | 4687 | `ad84dbdba9cb` |
| HTTP A | 4795 | 5036 | `51700022d7dc` |
| HTTP B | 5140 | 5341 | `553458aed556` |
| 切回 HTTP A | 5450 | 5651 | `51700022d7dc` |
| 一键恢复正式 | 5757 | 5915 | `4b6c3a7653aa` |
| 只清理当前环境抓包 | 6023 | 6205 | `4b6c3a7653aa` |

7 份 `dev8-debug-*-registration.txt` 均为通过。最后一次重启自动打开清理报告，当前分区的抓包已清理，未选业务数据库仍为 49,152 字节。截图见 `dev8-debug-cleanup-report.png`。这一流程使用调试样例内的本地注册服务，未访问第三方账号。

## 设备限制

停写或打开新库时被系统强杀、后台启动限制、全部旧版本升级与系统还原仍缺完整实测。已测的交接状态、损坏恢复和首次写入故障不能替代这些场景。运行期间依据可用物理内存限制并发，低内存时暂停重型任务。其他进程占用曾使空闲内存降至约 251 MiB，未能全程保持 0.5 GiB。

用户本轮没有专用真机。Android 14、15、16 及国产 ROM 的每机至少 20 次连续切换、后台拉起限制、任务栈残留、播放器与键盘焦点、真实折叠屏及分屏、通知与系统窗口授权撤回、重日志 5 分钟对比仍待真机验证。API 24、25 和 26 有窗口类型边界断言。使用 noBackupFilesDir 保存配置和历史，不将目录检查等同于系统备份或换机恢复实测。
