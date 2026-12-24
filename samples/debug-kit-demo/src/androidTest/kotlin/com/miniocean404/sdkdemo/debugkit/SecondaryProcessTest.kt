package com.miniocean404.sdkdemo.debugkit

import android.content.Intent
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecondaryProcessTest {
    @Test
    fun secondaryActivityShowsNoDebugEntry() {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        ActivityScenario.launch(MainActivity::class.java).use { main ->
            assertTrue(device.wait(Until.hasObject(By.res("debugkit.open")), 5_000))
            main.onActivity { it.startActivity(Intent(it, SecondaryActivity::class.java)) }
            try {
                assertTrue(device.wait(Until.hasObject(By.res("android", "text1")), 5_000))
                device.waitForIdle()
                assertFalse(device.hasObject(By.res("debugkit.open")))
            } finally {
                device.pressBack()
            }
        }
    }
}
