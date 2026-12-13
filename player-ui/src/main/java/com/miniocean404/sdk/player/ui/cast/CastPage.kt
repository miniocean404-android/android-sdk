package com.miniocean404.sdk.player.ui.cast

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.miniocean404.sdk.player.ui.R
import com.miniocean404.sdk.player.ui.env.PlayerAppEnvHolder
import com.miniocean404.sdk.player.ui.model.CastVideo
import com.miniocean404.sdk.player.ui.state.CastSelection
import com.miniocean404.sdk.player.ui.state.CastSheetState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Muted = Color(0xffa7a7a7)
private val Panel = Color(0xff171717)
private val Accent = Color(0xff00bebe)

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun CastPage(
    activity: ComponentActivity,
    request: () -> CastSheetState?,
    localFile: String?,
    pickLocalFile: (String?) -> Unit,
    back: () -> Unit,
) {
    val manager = remember { DLNACastManager.get() }
    val env = remember { PlayerAppEnvHolder.get() }
    val devices by manager.devices.collectAsState()
    val state by manager.playback.state.collectAsState()
    var allowed by remember {
        mutableStateOf(hasCastLocalNetworkPermission(activity) && env.isCastPermissionGranted(activity))
    }
    var scan by remember { mutableIntStateOf(0) }
    var searching by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<Int?>(null) }
    var mediaError by remember { mutableStateOf<String?>(null) }

    val scope = rememberCoroutineScope()
    var selecting by remember { mutableStateOf(false) }

    var selectedFile by rememberSaveable { mutableStateOf(localFile) }
    var requestedPermission by rememberSaveable { mutableStateOf(false) }
    var requestingPermission by rememberSaveable { mutableStateOf(false) }
    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            requestingPermission = false
            allowed = granted && env.isCastPermissionGranted(activity)
            if (allowed) scan++
        }
    val localTitle = stringResource(R.string.sdk_player_ui_cast_page_local_file)

    fun refresh() {
        allowed = hasCastLocalNetworkPermission(activity) && env.isCastPermissionGranted(activity)
        if (allowed) {
            scan++
        } else if (!requestingPermission) {
            requestedPermission = true
            requestingPermission = true
            permission.launch(CAST_LOCAL_NETWORK_PERMISSION)
        }
    }
    DisposableEffect(activity, env) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    allowed = hasCastLocalNetworkPermission(activity) && env.isCastPermissionGranted(activity)
                }
            }
        activity.lifecycle.addObserver(observer)
        onDispose { activity.lifecycle.removeObserver(observer) }
    }
    if (allowed) {
        DisposableEffect(activity, manager) {
            manager.init(activity)
            onDispose { manager.release(activity) }
        }
    }
    LaunchedEffect(Unit) { if (!allowed && !requestedPermission) refresh() }
    LaunchedEffect(allowed, scan) {
        searching = allowed
        if (allowed) {
            manager.search()
            delay(15_000)
            searching = false
        }
    }
    MaterialTheme(colorScheme = darkColorScheme(primary = Accent, surface = Panel, background = Color.Black)) {
        Column(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .safeDrawingPadding()
                .semantics { testTagsAsResourceId = true }
                .testTag("playerCastPage"),
        ) {
            Box(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 4.dp)) {
                IconButton(back, Modifier.align(Alignment.CenterStart).testTag("playerCastBack")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.sdk_player_ui_common_back), tint = Color.White)
                }
                Text(
                    if (searching) {
                        stringResource(
                            R.string.sdk_player_ui_cast_page_searching,
                        )
                    } else {
                        stringResource(R.string.sdk_player_ui_common_cast)
                    },
                    Modifier
                        .align(Alignment.Center)
                        .testTag(if (searching) "playerCastSearching" else "playerCastIdle"),
                    color = Color.White,
                    fontSize = 17.sp,
                )
                IconButton(::refresh, Modifier.align(Alignment.CenterEnd).testTag("playerCastRefresh")) {
                    Icon(Icons.Default.Refresh, stringResource(R.string.sdk_player_ui_common_refresh), tint = Color.White)
                }
            }
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                Text(
                    stringResource(R.string.sdk_player_ui_cast_page_wifi),
                    Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    color = Color.LightGray,
                    textAlign = TextAlign.Center,
                    fontSize = 15.sp,
                    lineHeight = 24.sp,
                )
                val sheet = request()
                val canSend = sheet?.canSendCurrentVideo?.invoke() == true
                if (sheet?.allowLocalFilePicker == true && env.castMediaPublisher != null) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = { pickLocalFile(selectedFile) },
                            modifier = Modifier.testTag("playerCastChooseLocalFile"),
                            enabled = !selecting,
                        ) {
                            Text(if (selectedFile == null) localTitle else stringResource(R.string.sdk_player_ui_cast_page_change_file))
                        }
                        if (selectedFile != null) {
                            TextButton(
                                onClick = { selectedFile = null },
                                modifier = Modifier.testTag("playerCastUseCurrentEpisode"),
                            ) { Text(stringResource(R.string.sdk_player_ui_cast_page_current_episode)) }
                        }
                    }
                }
                SectionTitle(stringResource(R.string.sdk_player_ui_cast_page_local), "DLNA")
                Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(12.dp)).testTag("playerCastDevices")) {
                    if (!allowed) {
                        TextButton(::refresh, Modifier.align(Alignment.CenterHorizontally).testTag("playerCastAllow")) {
                            Text(stringResource(R.string.sdk_player_ui_cast_page_allow))
                        }
                        if (requestedPermission && !requestingPermission) {
                            TextButton(
                                onClick = {
                                    val packageUri = Uri.fromParts("package", activity.packageName, null)
                                    activity.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri))
                                },
                                modifier = Modifier.align(Alignment.CenterHorizontally).testTag("playerCastPermissionSettings"),
                            ) { Text(stringResource(R.string.sdk_player_ui_cast_page_permission_settings)) }
                        }
                    } else if (devices.isEmpty()) {
                        Box(Modifier.fillMaxWidth().heightIn(min = 64.dp).testTag("playerCastEmpty"), contentAlignment = Alignment.Center) {
                            Text(stringResource(R.string.sdk_player_ui_cast_page_empty), color = Color.LightGray, fontSize = 14.sp)
                        }
                    }
                    (if (allowed) devices else emptyList()).forEach { device ->
                        Text(
                            device.getDisplayName(),
                            Modifier
                                .fillMaxWidth()
                                .clickable(enabled = canSend && !selecting) {
                                    if (selecting) return@clickable
                                    selecting = true
                                    scope.launch {
                                        try {
                                            val media =
                                                selectedFile?.let { CastSelection(CastVideo(it, localTitle, null, 0L)) {} }
                                                    ?: request()?.select()
                                            mediaError = null
                                            when {
                                                media == null -> {
                                                    mediaError = activity.getString(R.string.sdk_player_ui_cast_page_choose)
                                                }

                                                isLocalCastMedia(media.video.url) && env.castMediaPublisher == null -> {
                                                    mediaError = activity.getString(R.string.sdk_player_ui_cast_page_local_unavailable)
                                                }

                                                else -> {
                                                    manager.startVideo(
                                                        activity.applicationContext,
                                                        device,
                                                        media.video,
                                                        env.castMediaPublisher,
                                                    ) { error ->
                                                        mediaError = error
                                                        if (error == null) media.onCastSuccess()
                                                    }
                                                }
                                            }
                                        } finally {
                                            selecting = false
                                        }
                                    }
                                }.testTag("playerCastDevice_${device.type}_${device.id}")
                                .padding(16.dp),
                            color = Color.White,
                        )
                    }
                }
                state.active?.let { active ->
                    SectionTitle(
                        active.device.name ?: stringResource(R.string.sdk_player_ui_cast_page_receiver),
                        if (active.paused) {
                            stringResource(
                                R.string.sdk_player_ui_player_double_tap_paused,
                            )
                        } else {
                            stringResource(R.string.sdk_player_ui_cast_page_playing)
                        },
                    )
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(active.title, Modifier.weight(1f), color = Color.White)
                        val command = if (active.paused) CastCommand.Resume else CastCommand.Pause
                        TextButton(
                            { manager.controlVideo(command) },
                            Modifier.testTag(if (active.paused) "playerCastResume" else "playerCastPause"),
                            enabled = allowed && !state.pending,
                        ) {
                            Text(
                                if (active.paused) {
                                    stringResource(
                                        R.string.sdk_player_ui_cast_page_resume,
                                    )
                                } else {
                                    stringResource(R.string.sdk_player_ui_common_pause)
                                },
                            )
                        }
                        TextButton(
                            { manager.controlVideo(CastCommand.Stop) },
                            Modifier.testTag("playerCastStop"),
                            enabled = allowed && !state.pending,
                        ) { Text(stringResource(R.string.sdk_player_ui_cast_page_stop)) }
                    }
                }
                if (state.pending) {
                    Text(
                        stringResource(R.string.sdk_player_ui_cast_page_pending),
                        Modifier.padding(vertical = 6.dp).testTag("playerCastPending"),
                        color = Muted,
                    )
                }
                (mediaError ?: state.error)?.let {
                    Text(
                        it,
                        Modifier.testTag("playerCastError").padding(vertical = 6.dp),
                        color = Color(0xffffb4ab),
                    )
                }
                if (state.active != null && state.error != null) {
                    TextButton(manager::disconnectAfterFailure, Modifier.testTag("playerCastDisconnect")) {
                        Text(stringResource(R.string.sdk_player_ui_cast_page_disconnect))
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.sdk_player_ui_cast_page_remote), Modifier.weight(1f), color = Muted, fontSize = 13.sp)
                    TextButton(
                        {
                            info = R.string.sdk_player_ui_cast_page_manage
                        },
                        Modifier.testTag(
                            "playerCastManage",
                        ),
                    ) { Text(stringResource(R.string.sdk_player_ui_cast_page_manage_link), color = Muted) }
                }
                Column(
                    Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(12.dp)).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    PlatformRow(
                        stringResource(R.string.sdk_player_ui_cast_page_scan),
                        stringResource(R.string.sdk_player_ui_cast_page_scan_detail),
                    )
                    PlatformRow(
                        stringResource(R.string.sdk_player_ui_cast_page_account),
                        stringResource(R.string.sdk_player_ui_cast_page_account_detail),
                    )
                }
                Text(
                    stringResource(R.string.sdk_player_ui_cast_page_local_guide),
                    Modifier.padding(top = 20.dp),
                    color = Color.White,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    stringResource(R.string.sdk_player_ui_cast_page_guide_hint),
                    Modifier.padding(top = 6.dp),
                    color = Muted,
                    fontSize = 13.sp,
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .background(Panel, RoundedCornerShape(12.dp))
                        .clickable { info = R.string.sdk_player_ui_cast_page_guide }
                        .testTag("playerCastTutorial")
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.Cast, null, tint = Accent)
                    Text(
                        stringResource(R.string.sdk_player_ui_cast_page_dlna),
                        Modifier.weight(1f).padding(horizontal = 12.dp),
                        color = Color.White,
                    )
                    Text(stringResource(R.string.sdk_player_ui_cast_page_tutorial), color = Accent)
                }
                TextButton(
                    { info = R.string.sdk_player_ui_cast_page_help },
                    Modifier.align(Alignment.CenterHorizontally).testTag("playerCastHelp"),
                ) {
                    Text(stringResource(R.string.sdk_player_ui_cast_page_help_link), color = Muted)
                }
            }
        }
        info?.let { title ->
            val body =
                when (title) {
                    R.string.sdk_player_ui_cast_page_manage -> {
                        devices
                            .joinToString(
                                "\n",
                            ) { it.getDisplayName() }
                            .ifEmpty { activity.getString(R.string.sdk_player_ui_cast_page_no_lan) }
                    }

                    R.string.sdk_player_ui_cast_page_guide -> {
                        stringResource(R.string.sdk_player_ui_cast_page_steps)
                    }

                    else -> {
                        stringResource(R.string.sdk_player_ui_cast_page_troubleshoot)
                    }
                }
            AlertDialog(
                onDismissRequest = { info = null },
                title = { Text(stringResource(title)) },
                text = { Text(body) },
                confirmButton = {
                    TextButton(
                        { info = null },
                        Modifier.testTag("playerCastInfoClose"),
                    ) { Text(stringResource(R.string.sdk_player_ui_common_off)) }
                },
            )
        }
    }
}

@Composable
private fun SectionTitle(
    title: String,
    value: String,
) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), color = Muted, fontSize = 13.sp)
        Text(value, color = Muted, fontSize = 13.sp)
    }
}

@Composable
private fun PlatformRow(
    title: String,
    detail: String,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 16.sp)
            Text(detail, Modifier.padding(top = 3.dp), color = Muted, fontSize = 13.sp)
        }
        Text(
            stringResource(R.string.sdk_player_ui_cast_page_unavailable),
            Modifier.background(Color(0xff292929), RoundedCornerShape(20.dp)).padding(horizontal = 12.dp, vertical = 6.dp),
            color = Muted,
            fontSize = 12.sp,
        )
    }
}
