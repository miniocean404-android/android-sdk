package com.miniocean404.sdkdemo.playback

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.miniocean404.sdk.adaptive.LocalAdaptiveWindow
import com.miniocean404.sdk.adaptive.currentAdaptiveWindow
import com.miniocean404.sdk.filebrowser.ui.FileBrowserScreen
import com.miniocean404.sdk.player.api.PlayerController
import com.miniocean404.sdk.player.api.PlayerSource
import com.miniocean404.sdk.player.exo.ExoPlayerFactory
import com.miniocean404.sdk.player.ijk.IjkPlayerFactory
import com.miniocean404.sdk.player.mpv.MpvPlayerFactory
import com.miniocean404.sdk.player.system.SystemPlayerFactory
import com.miniocean404.sdk.player.ui.classic.ClassicPlayer
import com.miniocean404.sdk.player.ui.portrait.PortraitComment
import com.miniocean404.sdk.player.ui.portrait.PortraitComments
import com.miniocean404.sdk.player.ui.portrait.PortraitPlayer
import com.miniocean404.sdk.player.ui.portrait.PortraitShareAction
import com.miniocean404.sdk.player.ui.portrait.PortraitSocial
import com.miniocean404.sdk.player.vlc.VlcPlayerFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

internal val demoEngines = listOf(ExoPlayerFactory, IjkPlayerFactory, MpvPlayerFactory, VlcPlayerFactory, SystemPlayerFactory)

class PlaybackActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CompositionLocalProvider(LocalAdaptiveWindow provides currentAdaptiveWindow()) {
                MaterialTheme(
                    colorScheme =
                        lightColorScheme(
                            primary = Color(0xFF5082F3),
                            surface = Color.White,
                            surfaceContainerLow = Color(0xFFF6F6F6),
                            surfaceContainerHigh = Color(0xFFEDEDED),
                            surfaceContainerHighest = Color(0xFFF2F2F2),
                            secondaryContainer = Color(0xFFF1F1F1),
                            onSecondaryContainer = Color.Black,
                        ),
                ) {
                    Surface(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) { Home() }
                }
            }
        }
    }
}

@Composable
private fun Home() {
    val context = LocalContext.current
    var files by remember { mutableStateOf(false) }
    var videos by remember { mutableStateOf(emptyList<Uri>()) }
    var sample by remember { mutableStateOf<Uri?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val choose = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { videos = it }
    LaunchedEffect(context) {
        try {
            sample =
                withContext(Dispatchers.IO) {
                    val file = File(context.cacheDir, "pattern.mp4")
                    context.assets.open("player-test-pattern.mp4").use { input -> file.outputStream().use { input.copyTo(it) } }
                    Uri.fromFile(file)
                }
        } catch (e: IOException) {
            error = "示例视频读取失败，${e.message}"
        }
    }
    BackHandler(files || videos.isNotEmpty()) {
        if (videos.isNotEmpty()) videos = emptyList() else files = false
    }
    when {
        videos.isNotEmpty() -> {
            Watch(videos) { videos = emptyList() }
        }

        files -> {
            FileBrowserScreen(onBack = { files = false })
        }

        else -> {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("播放与文件", style = MaterialTheme.typography.headlineLarge)
                Button({ videos = listOfNotNull(sample) }, Modifier.testTag("demo.sample"), enabled = sample != null) { Text("播放测试片") }
                Button({ choose.launch(arrayOf("video/*")) }, Modifier.testTag("demo.choose")) { Text("选择本地剧集") }
                Button({ files = true }, Modifier.testTag("demo.files")) { Text("文件浏览器") }
                error?.let { Text(it) }
            }
        }
    }
}

@Composable
private fun Watch(
    videos: List<Uri>,
    exit: () -> Unit,
) {
    val context = LocalContext.current
    val controller = remember { PlayerController(context, demoEngines) }
    DisposableEffect(controller) { onDispose { controller.release() } }
    var index by remember { mutableIntStateOf(0) }
    var portrait by remember { mutableStateOf(true) }
    var favorite by remember { mutableStateOf(false) }
    val likes = remember(videos) { androidx.compose.runtime.mutableStateMapOf<Int, Boolean>() }
    val threads = remember(videos) { androidx.compose.runtime.mutableStateMapOf<Int, List<PortraitComment>>() }
    val comments = threads[index].orEmpty()
    val episodes = remember(videos) { videos.indices.map { "第${it + 1}集" } }
    val title = if (videos.first().scheme == "file") "播放测试片" else "本地剧集"
    val state by controller.state.collectAsStateWithLifecycle()
    val select: (Int) -> Unit = { next ->
        index = next
        controller.open(PlayerSource(videos[next].toString()))
    }
    LaunchedEffect(controller) { select(0) }
    LaunchedEffect(state.ended) {
        if (state.ended && index < videos.lastIndex) select(index + 1)
    }
    var resume by remember { mutableStateOf(false) }
    LifecycleStartEffect(controller) {
        if (resume) controller.play()
        onStopOrDispose {
            resume = controller.state.value.playWhenReady && !controller.state.value.ended
            controller.pause()
        }
    }
    if (portrait) {
        PortraitPlayer(
            controller,
            title,
            episodes,
            index,
            select,
            exit,
            onClassic = { portrait = false },
            description = "共 ${episodes.size} 集",
            previewUri = videos[index],
            social = PortraitSocial(favorite, likes[index] == true, { favorite = it }, { likes[index] = it }),
            comments =
                PortraitComments(
                    items = comments,
                    onSend = { text ->
                        threads[index] = listOf(PortraitComment(comments.size.toString(), "我", text)) + comments
                    },
                    onLike = { item ->
                        threads[index] =
                            comments.map {
                                if (it.id == item.id) it.copy(liked = !it.liked, likes = if (it.liked) 0 else 1) else it
                            }
                    },
                ),
            shareActions =
                listOf(
                    PortraitShareAction("复制标题") {
                        context
                            .getSystemService(ClipboardManager::class.java)
                            .setPrimaryClip(ClipData.newPlainText("视频标题", "$title · ${episodes[index]}"))
                    },
                ),
            onShare =
                if (videos[index].scheme == "content") {
                    {
                        val intent =
                            Intent(Intent.ACTION_SEND).apply {
                                type = "video/*"
                                putExtra(Intent.EXTRA_STREAM, videos[index])
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                        context.startActivity(Intent.createChooser(intent, "分享视频"))
                    }
                } else {
                    null
                },
        )
    } else {
        ClassicPlayer(controller, title, Modifier.fillMaxSize(), exit, { portrait = true }) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                episodes.forEachIndexed { i, label ->
                    Button({ select(i) }, Modifier.testTag("demo.episode.$i"), enabled = index != i) { Text(label) }
                }
            }
        }
    }
}
