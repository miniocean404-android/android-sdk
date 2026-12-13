@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.miniocean404.sdk.player.ui

import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.miniocean404.sdk.player.PlayerHelper
import com.miniocean404.sdk.player.ui.R
import com.miniocean404.sdk.player.ui.env.PlayerAppEnvHolder
import com.miniocean404.sdk.player.ui.model.CastDevice
import com.miniocean404.sdk.player.ui.state.CastSheetState
import com.miniocean404.sdk.player.ui.theme.AVBoxTheme
import kotlinx.coroutines.launch

@Composable
internal fun MusicCastSheet(
    sheet: CastSheetState,
    onDismiss: () -> Unit,
) {
    AVBoxTheme(manageStatusBarIcons = false) {
        CastSheetContent(sheet, onDismiss)
    }
}

@Composable
private fun CastSheetContent(
    sheet: CastSheetState,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val castFailedText = stringResource(R.string.sdk_player_ui_toast_cast_failed)
    val activity = remember(context) { context.findActivityOrNull() }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val devices = remember { LinkedHashMap<String, CastDevice>() }
    var deviceList by remember { mutableStateOf(emptyList<CastDevice>()) }
    var searchFinished by remember { mutableStateOf(false) }
    var scanToken by remember { mutableIntStateOf(1) }
    var canScan by remember { mutableStateOf(PlayerAppEnvHolder.get().isCastPermissionGranted(context)) }

    val addDevice: (CastDevice) -> Unit = { device ->
        devices[device.type.toString() + ":" + device.id] = device
        deviceList = devices.values.toList()
    }

    val applyGranted: (Boolean) -> Unit = { granted ->
        canScan = granted
        if (granted) scanToken++
    }

    LaunchedEffect(Unit) {
        val act = activity
        if (!canScan && act != null) {
            PlayerAppEnvHolder.get().requestCastPermission(act, true) { granted ->
                applyGranted(granted)
            }
        }
    }

    DisposableEffect(scanToken, canScan) {
        searchFinished = false
        val scanning = canScan
        if (!scanning) return@DisposableEffect onDispose { }
        val discovery =
            PlayerAppEnvHolder.get().startCastDiscovery(context) { device ->
                mainHandler.post { addDevice(device) }
            }
        mainHandler.postDelayed({ searchFinished = true }, 15000)
        onDispose {
            mainHandler.removeCallbacksAndMessages(null)
            discovery.stop(context)
        }
    }

    val scope = rememberCoroutineScope()
    val castToDevice: (CastDevice, () -> Unit) -> Unit = { device, dismiss ->
        scope.launch {
            val media = sheet.select()
            if (media == null) {
                Toast.makeText(context, R.string.sdk_player_ui_cast_page_choose, Toast.LENGTH_LONG).show()
                return@launch
            }
            PlayerAppEnvHolder.get().castTo(device, media.video) { success, message ->
                mainHandler.post {
                    if (success) {
                        media.onCastSuccess()
                        dismiss()
                    } else {
                        Toast.makeText(context, message ?: castFailedText, Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    PlayerDialog(onDismiss = onDismiss) {
        val dismiss = LocalPlayerSheetDismiss.current
        SheetPanel(width = playerDim(R.dimen.sdk_player_ui_vs_520)) {
            Spacer(Modifier.height(playerDim(R.dimen.sdk_player_ui_vs_24)))
            SheetTitle(stringResource(R.string.sdk_player_ui_cast_title))
            Spacer(Modifier.height(playerDim(R.dimen.sdk_player_ui_vs_15)))
            Text(
                text = stringResource(R.string.sdk_player_ui_cast_hint),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = playerTextSize(R.dimen.sdk_player_ui_ts_18),
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = playerDim(R.dimen.sdk_player_ui_vs_30)),
            )
            Spacer(Modifier.height(playerDim(R.dimen.sdk_player_ui_vs_20)))
            Box(
                Modifier
                    .padding(horizontal = playerDim(R.dimen.sdk_player_ui_vs_30))
                    .fillMaxWidth()
                    .height(playerDim(R.dimen.sdk_player_ui_vs_200)),
            ) {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(playerDim(R.dimen.sdk_player_ui_vs_10))) {
                    items(deviceList, key = { it.type.toString() + ":" + it.id }) { device ->
                        SheetButton(
                            text = "${device.name}  ${if (device.type == CastDevice.TYPE_DLNA) "DLNA  " else "TVBox  "}${device.id}",
                            onClick = { castToDevice(device, dismiss) },
                            modifier = Modifier.fillMaxWidth().testTag("playerCastDevice_${device.type}_${device.id}"),
                        )
                    }
                }
                if (!canScan) {
                    Text(
                        text = stringResource(R.string.sdk_player_ui_cast_permission_hint),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = playerTextSize(R.dimen.sdk_player_ui_ts_20),
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.Center),
                    )
                } else if (deviceList.isEmpty() && !searchFinished) {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        ContainedLoadingIndicator(Modifier.size(64.dp))
                        Spacer(Modifier.height(playerDim(R.dimen.sdk_player_ui_vs_10)))
                        Text(
                            text = stringResource(R.string.sdk_player_ui_cast_searching),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = playerTextSize(R.dimen.sdk_player_ui_ts_20),
                            fontWeight = FontWeight.Medium,
                        )
                    }
                } else if (deviceList.isEmpty() && searchFinished) {
                    Text(
                        text = stringResource(R.string.sdk_player_ui_cast_no_device),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = playerTextSize(R.dimen.sdk_player_ui_ts_20),
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
            }
            Spacer(Modifier.height(playerDim(R.dimen.sdk_player_ui_vs_20)))
            Row(
                Modifier
                    .padding(horizontal = playerDim(R.dimen.sdk_player_ui_vs_30))
                    .fillMaxWidth()
                    .height(playerDim(R.dimen.sdk_player_ui_vs_50)),
                horizontalArrangement = Arrangement.spacedBy(playerDim(R.dimen.sdk_player_ui_vs_20)),
            ) {
                SheetButton(text = stringResource(R.string.sdk_player_ui_common_refresh), onClick = {
                    devices.clear()
                    deviceList = emptyList()
                    if (PlayerAppEnvHolder.get().isCastPermissionGranted(context)) {
                        applyGranted(true)
                    } else {
                        val act = activity
                        if (act != null) {
                            PlayerAppEnvHolder.get().requestCastPermission(act, false) { granted ->
                                applyGranted(granted)
                            }
                        }
                    }
                }, modifier = Modifier.weight(1f))
                SheetButton(text = stringResource(R.string.sdk_player_ui_common_cancel), onClick = dismiss, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(playerDim(R.dimen.sdk_player_ui_vs_24)))
        }
    }
}
