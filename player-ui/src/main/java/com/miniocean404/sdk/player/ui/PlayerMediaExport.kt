package com.miniocean404.sdk.player.ui

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.ContentResolver
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.annotation.StringRes
import com.miniocean404.sdk.player.ui.env.PlayerAppEnvHolder
import com.miniocean404.sdk.player.ui.state.PlayerMediaActions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

internal class PlayerMediaExport(
    private val container: PlayContainer,
    private val scope: CoroutineScope,
) : PlayerMediaActions {
    private var sharing: Job? = null
    private var capturing: Job? = null

    override fun shareVideo() {
        if (sharing?.isActive == true) return
        val activity = container.attachedActivity ?: return
        val title = container.uiState().title
        sharing =
            export(R.string.sdk_player_ui_player_chrome_share_failed) {
                val noVideo = container.context.getString(R.string.sdk_player_ui_player_chrome_no_video)
                val view = container.kernelView ?: throw IOException(noVideo)
                val url = container.scheduler.getCastUrl(view.currentUrl)
                if (url.isNullOrBlank()) throw IOException(noVideo)
                val source = Uri.parse(url).normalizeScheme()
                val local =
                    source.scheme == null || source.scheme == ContentResolver.SCHEME_FILE ||
                        source.scheme == ContentResolver.SCHEME_CONTENT
                // Only grant read access to a local item that the active video decoder has opened.
                if (local && !view.hasVideoOutput) throw IOException(noVideo)
                val shareAuthority = PlayerAppEnvHolder.impl?.shareAuthority
                val send = withContext(Dispatchers.IO) { playerShareIntent(activity, source, title, shareAuthority) }
                if (container.isAttached() && !activity.isDestroyed) {
                    activity.startActivity(Intent.createChooser(send, null))
                }
            }
    }

    override fun saveVideoFrame() {
        if (capturing?.isActive == true) return
        capturing =
            export(R.string.sdk_player_ui_player_chrome_capture_failed) {
                val view = container.kernelView
                if (view == null ||
                    !view.hasVideoOutput
                ) {
                    throw IOException(container.context.getString(R.string.sdk_player_ui_player_chrome_no_video))
                }
                val state = container.uiState()
                val title = state.title
                val position = view.currentPosition
                val revision = container.playbackRevision
                val url = view.currentUrl

                fun ownsFrame() =
                    container.playbackRevision == revision && container.isAttached() &&
                        container.kernelView === view && view.currentUrl == url &&
                        container.ownsEngineContent() && container.scheduler.isSameStartedContent()
                if (!ownsFrame()) return@export
                val comments =
                    view.getDanmuView()?.takeIf { state.danmuOpen }?.let {
                        captureComments(it, state.videoRect)
                    }
                val frame = view.captureVideoFrame()
                if (!ownsFrame()) {
                    frame.recycle()
                    comments?.recycle()
                    return@export
                }
                state.showCapture(PlayerCapturedFrame(frame, comments, title, position))
            }
    }

    override fun openFilmShare() {
        val state = container.uiState()
        val view = container.kernelView
        val vod = container.scheduler.vod()
        val film = PlayerImageShare.Film(filmShareArtwork(vod), vod?.pic)
        state.openImageShare(film)
        if (view?.hasVideoOutput != true || !container.ownsEngineContent() || !container.scheduler.isSameStartedContent()) return
        val revision = container.playbackRevision
        export(R.string.sdk_player_ui_player_chrome_capture_failed) {
            val frame = view.captureVideoFrame()
            if (container.isAttached() && container.playbackRevision == revision && state.imageShare === film) {
                film.currentFrame = frame
            } else {
                frame.recycle()
            }
        }
    }

    override fun shareImage(
        bitmap: Bitmap,
        target: ComponentName?,
    ) {
        if (sharing?.isActive == true) return
        val activity = container.attachedActivity ?: return
        sharing =
            export(R.string.sdk_player_ui_player_share_image_failed) {
                val shareAuthority = PlayerAppEnvHolder.impl?.shareAuthority
                val intent = withContext(Dispatchers.IO) { playerImageIntent(activity, bitmap, shareAuthority) }
                if (container.isAttached() && !activity.isDestroyed) {
                    activity.startActivity(if (target == null) Intent.createChooser(intent, null) else intent.setComponent(target))
                }
            }
    }

    override fun saveImage(bitmap: Bitmap) {
        if (sharing?.isActive == true) return
        sharing =
            export(R.string.sdk_player_ui_player_chrome_capture_failed) {
                withContext(Dispatchers.IO) { savePlayerFrame(container.context, bitmap) }
                Toast.makeText(container.context, R.string.sdk_player_ui_player_chrome_capture_saved, Toast.LENGTH_SHORT).show()
            }
    }

    private fun export(
        @StringRes errorMessage: Int,
        action: suspend () -> Unit,
    ): Job =
        scope.launch {
            try {
                action()
            } catch (error: IOException) {
                showError(errorMessage, error)
            } catch (error: SecurityException) {
                showError(errorMessage, error)
            } catch (error: ActivityNotFoundException) {
                showError(errorMessage, error)
            }
        }

    private fun showError(
        @StringRes message: Int,
        cause: Exception,
    ) {
        val context = container.context
        Toast.makeText(context, context.getString(message, cause.localizedMessage), Toast.LENGTH_LONG).show()
    }
}
