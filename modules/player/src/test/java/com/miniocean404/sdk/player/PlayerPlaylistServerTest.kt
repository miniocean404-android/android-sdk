package com.miniocean404.sdk.player

import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URI

class PlayerPlaylistServerTest {
    @Test
    fun purifiedPlaylistCanBeReadByPlayerAndDashKeepsItsBytes() {
        PlayerPlaylistServer().use { server ->
            val playlist = "#EXTM3U\n#EXTINF:10,\nhttps://media.example/episode.ts\n"
            val key = server.putM3u8(playlist)
            val response = URI(server.address(true) + "proxyM3u8?k=$key").toURL().openConnection() as HttpURLConnection
            try {
                assertEquals(200, response.responseCode)
                assertEquals("application/vnd.apple.mpegurl", response.contentType)
                assertEquals(playlist, response.inputStream.bufferedReader().use { it.readText() })
            } finally {
                response.disconnect()
            }

            val dash = "<MPD>字幕与音轨</MPD>".toByteArray(Charsets.UTF_8)
            server.putDash(dash)
            val url = URI(server.address(true) + "dash/proxy.mpd").toURL()
            assertEquals(dash.toList(), url.openStream().use { it.readBytes().toList() })
        }
    }
}
