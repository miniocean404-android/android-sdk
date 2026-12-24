package com.miniocean404.sdkdemo.debugkit

import android.app.ActivityManager
import android.app.Application
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.miniocean404.sdk.debugkit.environment.DebugEnvironmentConfig
import com.miniocean404.sdk.debugkit.environment.EnvironmentDefinition
import com.miniocean404.sdk.debugkit.environment.EnvironmentPresets
import com.miniocean404.sdk.debugkit.environment.ModePresets
import com.miniocean404.sdk.debugkit.environment.ProtocolPolicy
import com.miniocean404.sdk.debugkit.environment.SerialPolicy
import com.miniocean404.sdk.debugkit.ui.DebugKit
import com.miniocean404.sdk.debugkit.ui.DebugKitOwner
import com.miniocean404.sdk.infrastructure.environment.EnvironmentSnapshot
import com.miniocean404.sdk.infrastructure.storage.PartitionResource
import com.miniocean404.sdk.infrastructure.storage.PartitionStorage
import com.miniocean404.sdk.infrastructure.storage.ResourceHandler
import com.miniocean404.sdk.shared.network.BusinessSerial
import java.io.File
import java.io.IOException

class SampleApplication :
    Application(),
    DebugKitOwner {
    private val storage by lazy { PartitionStorage(this) }
    private val serial =
        SerialPolicy(
            hostSerial = { "HOST-0000" },
            presets = mapOf("A" to "TEST-0001", "B" to "TEST-0002"),
            allowedServices = setOf("api"),
            isValid = { it == "HOST-0000" || Regex("TEST-[0-9]{4}").matches(it) },
        )
    internal lateinit var database: SampleDatabase
        private set
    private lateinit var registration: RegistrationClient

    override val debugKit: DebugKit by lazy {
        DebugKit(
            this,
            presets =
                EnvironmentPresets(
                    1,
                    "production",
                    mapOf(
                        "production" to EnvironmentDefinition("正式", mapOf("api" to PRODUCTION_API)),
                        "test" to EnvironmentDefinition("测试", mapOf("api" to "https://localhost:38443/test/")),
                    ),
                ),
            modes = ModePresets(testEnvironmentId = "test", testSerialId = "A"),
            serial = serial,
            protocol = ProtocolPolicy(mapOf("api" to setOf("http://localhost:38443/test/")), setOf("api")),
            blockingProcesses = {
                requireNotNull(getSystemService(ActivityManager::class.java))
                    .runningAppProcesses
                    .orEmpty()
                    .map { it.processName }
                    .filter { it == "$packageName:secondary" }
            },
            storage = storage,
            openResources = ::openResources,
            stopRequests = { registration.close() },
        )
    }

    internal fun startBusiness() = environmentStartup.also { it.start() }

    internal suspend fun business(): RegistrationClient {
        startBusiness().await()
        return registration
    }

    internal fun createBusiness(
        snapshot: EnvironmentSnapshot,
        config: DebugEnvironmentConfig,
    ): RegistrationClient {
        val value = serial.value(config.serial)
        return RegistrationClient(snapshot, BusinessSerial(value, testOnly = value.startsWith("TEST-")))
    }

    private suspend fun openResources(
        snapshot: EnvironmentSnapshot,
        config: DebugEnvironmentConfig,
    ) {
        val table = storage.track(snapshot, "database", "registration")
        storage.registerHandler(
            "database",
            "registration",
            object : ResourceHandler {
                override fun owns(resource: PartitionResource) = resource.category == "database" && resource.logicalId == "registration"

                override suspend fun bytes(resource: PartitionResource): Long {
                    val path = getDatabasePath(storage.databaseName(resource))
                    return listOf("", "-journal", "-wal", "-shm").sumOf { File(path.path + it).length() }
                }

                override suspend fun clear(resource: PartitionResource) {
                    val name = storage.databaseName(resource)
                    if (getDatabasePath(name).exists() && !deleteDatabase(name)) throw IOException("无法删除注册数据库")
                }
            },
        )
        val db =
            Room
                .databaseBuilder(this, SampleDatabase::class.java, storage.databaseName(table))
                .setDriver(BundledSQLiteDriver())
                .build()
        try {
            db.partition().remember(OpenedPartition(partitionKey = snapshot.partitionKey))
            check(db.partition().key() == snapshot.partitionKey) { "数据库与当前请求分区不一致" }
            storage.registerActive(table) { db.close() }
        } catch (failure: Exception) {
            db.close()
            throw failure
        }
        database = db
        registration = createBusiness(snapshot, config)
    }

    internal fun show(activity: ComponentActivity) {
        activity.setContent { SampleScreen(this) }
    }
}
