# 环境分区存储

业务进程共享一个 `PartitionStorage(applicationContext)`。Room 工厂使用 `databaseName(snapshot, logicalId)`。HTTP 缓存使用 `httpCacheDirectory(snapshot, logicalId)`，按 `http-cache` 登记。业务缓存使用 `cacheDirectory(snapshot, logicalId)`，按 `cache` 登记。两类缓存各有独立目录，可使用同一逻辑标识。旧版通过 `cacheDirectory` 创建的缓存继续按 `cache` 管理。主题、语言、播放器偏好和纯离线记录继续使用宿主原来的共享存储入口。分区逻辑标识使用开发时定义的常量。

启动时按类别、逻辑标识调用 `registerHandler`，处理器凭历史资源判断归属，从 `databaseName(resource)` 或 `cachePath(resource)` 定位文件。统计数据库占用时包括其 WAL 等伴随文件，无需打开业务库。第三方自管资源通过 `track` 登记。每次创建活跃写入者前登记 `registerActive`，宿主应在自己的生命周期锁内协调登记、启用和关闭；回调须等待写入结束，且不得重入 registry。停止后该进程不能重新启用所停资源。清理处理器需支持对同一资源重试。

持久任务在调度时保存创建分区，执行时调用 `runPartitionTask`，按传入的分区取凭证和回写。记录跳过阶段后，本次任务应正常结束。
