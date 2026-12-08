package com.miniocean404.sdk.player

import android.app.Activity
import android.content.Context
import android.widget.ImageView
import com.miniocean404.sdk.player.port.MagnetHandler
import okhttp3.OkHttpClient

public object PlayerEnv {
    public fun interface ArtworkLoader {
        public fun load(
            url: String,
            view: ImageView,
        ): Handle
    }

    public fun interface Handle {
        public fun dispose()
    }

    public interface ExternalPlayerControl {
        public fun isAvailable(): Boolean

        public fun run(
            activity: Activity,
            url: String,
            title: String,
            subtitle: String,
            headers: HashMap<String, String>?,
        ): Boolean
    }

    @Volatile
    internal var debug: Boolean = false

    @Volatile
    public var appContext: Context? = null

    @Volatile
    public var httpClient: OkHttpClient? = null

    @Volatile
    internal var artworkLoader: ArtworkLoader? = null

    @Volatile
    internal var externalPlayerControl: ExternalPlayerControl? = null

    @Volatile
    internal var magnetHandler: MagnetHandler? = null

    @Volatile
    public var contextWrapper: (Context) -> Context = { it }

    @Volatile
    internal var memoryCacheClearer: Runnable? = null

    @Volatile
    internal var dataPortsInstaller: Runnable? = null

    @Volatile
    public var viewContextWrapper: (Context) -> Context = { it }
}
