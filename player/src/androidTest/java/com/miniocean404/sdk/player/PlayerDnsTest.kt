package com.miniocean404.sdk.player

import androidx.test.ext.junit.runners.AndroidJUnit4
import okhttp3.OkHttpClient
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.net.UnknownHostException

@RunWith(AndroidJUnit4::class)
class PlayerDnsTest {
    @Test
    fun existingClientUsesUpdatedSelectionAndReportsInvalidServer() {
        val before = PlayerKv.get(PlayerKvKeys.DOH_URL, 0)
        try {
            val dns = PlayerDns(OkHttpClient(), emptyList())
            PlayerKv.put(PlayerKvKeys.DOH_URL, 1)
            val error = assertThrows(UnknownHostException::class.java) { dns.lookup("localhost") }
            assertTrue(error.message.orEmpty().contains("localhost"))
            PlayerKv.put(PlayerKvKeys.DOH_URL, 0)
            assertTrue(dns.lookup("localhost").any { it.isLoopbackAddress })
        } finally {
            PlayerKv.put(PlayerKvKeys.DOH_URL, before)
        }
    }
}
