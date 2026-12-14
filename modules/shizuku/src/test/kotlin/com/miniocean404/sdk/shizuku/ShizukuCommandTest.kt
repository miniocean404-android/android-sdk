package com.miniocean404.sdk.shizuku
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShizukuCommandTest {
    @Test
    fun `catalog contains exactly four registered commands`() {
        assertEquals(4, ShizukuCommandCatalog.size)
        assertEquals(
            ShizukuCommandId.entries.toSet(),
            ShizukuCommandCatalog.map { it.id }.toSet(),
        )
        assertTrue(ShizukuCommandCatalog.all { isRegisteredCommand(it.id) })
    }

    @Test
    fun `masked package name hides the full identifier`() {
        val packageName = "com.example.secret.app"
        val masked = maskPackageName(packageName)

        assertFalse(masked.contains("example"))
        assertFalse(masked.contains("secret"))
        assertNotEquals(packageName, masked)
        assertTrue(masked.startsWith("com***"))
    }

    @Test
    fun `masked package name is stable and distinguishes packages`() {
        assertEquals(maskPackageName("com.example.one"), maskPackageName("com.example.one"))
        assertNotEquals(maskPackageName("com.example.one"), maskPackageName("com.example.two"))
    }

    @Test
    fun `installed app parsing never exposes the original package name`() {
        val output =
            buildAnonymizedAppsOutput(
                listOf("com.example.alpha", "com.example.beta"),
            )

        assertEquals(2, output.rows.size)
        assertTrue(output.rows.none { it.value.contains("com.example") })
        assertTrue(output.rows.all { it.value.startsWith("com***") })
    }

    @Test
    fun `status requires installation running and permission`() {
        val ready =
            deriveShizukuStatus(
                managerInstalled = true,
                binderAlive = true,
                permission = ShizukuPermissionState.Granted,
                rationale = false,
                emulator = true,
                serviceVersion = 13,
                checkedAtMillis = 1L,
                error = null,
            )
        assertTrue(ready.canExecuteCommands)
        assertFalse(ready.copy(permission = ShizukuPermissionState.Denied).canExecuteCommands)
        assertFalse(ready.copy(running = false).canExecuteCommands)
    }

    @Test
    fun `emulator detection covers common fingerprints`() {
        assertTrue(isEmulatorEnvironment("google/sdk_gphone64/x86_64:15", "sdk_gphone64_x86_64", "ranchu"))
        assertFalse(isEmulatorEnvironment("google/panther/panther:15", "Pixel 7", "panther"))
    }

    @Test
    fun `device info parser reads getprop output`() {
        val output =
            parseDeviceInfoOutput(
                """
                [ro.product.model]: [Pixel 7]
                [ro.product.brand]: [google]
                [ro.build.version.release]: [15]
                [ro.build.version.sdk]: [35]
                [ro.product.cpu.abi]: [arm64-v8a]
                [ro.build.id]: [AP4A]
                """.trimIndent(),
            )

        assertEquals("Pixel 7", output.summary.substringAfter(' '))
        assertEquals("15", output.rows.first { it.label == "Android 版本" }.value)
    }

    @Test
    fun `storage parser handles expected df output`() {
        val output =
            parseStorageStatusOutput(
                "Filesystem 1K-blocks Used Available Use% Mounted on\n" +
                    "/dev/block/dm-1 100000000 50000000 50000000 50% /data\n",
            )

        assertEquals("50%", output.rows.first { it.label == "使用率" }.value)
        assertTrue(
            output.rows
                .first { it.label == "总容量" }
                .value
                .isNotBlank(),
        )
    }

    @Test
    fun `storage parser reports unexpected output without fabricating numbers`() {
        val output = parseStorageStatusOutput("df: /data: Permission denied")
        assertEquals("命令未返回预期格式", output.rows.single().value)
    }
}
