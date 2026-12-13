package com.miniocean404.sdkdemo.qrcode

import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QrCodeDemoTest {
    @get:Rule
    val activity = ActivityScenarioRule(QrCodeDemoActivity::class.java)

    @Test
    fun generatesAndReadsQrCodeThroughReleaseApplication() {
        onView(withId(R.id.qr_demo_run)).perform(click())
        onView(withId(R.id.qr_demo_decoded)).check(matches(withText("识别结果：二维码 SDK 验收 https://example.com/?q=样例")))
    }
}
