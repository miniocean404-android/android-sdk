# SDK 拆仓与历史追溯

从 Mini Tool 提交 `56a004af30d021ad03230ab38849859cf34eb873` 执行 `git subtree split --prefix=android-sdk`。提取的 30 个提交以 `4e94c958323d055f438d7b694c58aa4b01ed5bdf` 为顶端，根树为 `0be949e1adad0234730773482e7c4bc3eae7e911`。合并提交 `94d8cbe` 保留目标仓库原有的 `c02fea1` 和提取历史。

子树历史从各库进入 `android-sdk/` 起算。更早的变更在原宿主仓库 `miniocean404-android/android-tool-compose` 中查阅。表中前两列提交均属于原宿主，最后一列为本仓库中对应的切换提交。

| 原模块路径 | 移除旧模块前的提交 | 宿主切换提交 | 提取后 |
| --- | --- | --- | --- |
| `core/qrcode/` | `bd72e3eb05e3dd76fcc4d56a59a2d884b0b3519e` | `c05f8aa` | `15108bc` |
| `core/adaptive/` | `ff950b30d6afc87ad9219b6ddcdc179444108c25` | `d4c1af8` | `5147ecb` |
| `core/player/` | `d4c1af8d2f16188abf451239666f43d828037bde` | `248ad3f` | `65a5bc1` |
| `core/player-ui/` | `d4c1af8d2f16188abf451239666f43d828037bde` | `248ad3f` | `65a5bc1` |

例如在宿主运行 `git log d4c1af8 -- core/player/`，在本仓库运行 `git log 4e94c95 -- player/`。二维码独立库初建于 `b255d76`，早于宿主切换。旧版窗口库交付见[原件和校验和](../../legacy/adaptive/README.md)。
