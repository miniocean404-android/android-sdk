package com.miniocean404.sdk.debugkit.ui

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.roundToInt

/** Full safe host height for an overlay already sized to the panel. */
internal val LocalPanelHostHeightPx = compositionLocalOf<Int?> { null }

@Serializable
internal data class PanelPreference(
    val half: Boolean = false,
    val defaultFraction: Float = 0.5f,
    val rememberHeight: Boolean = true,
    val portrait: Float? = null,
    val landscape: Float? = null,
) {
    init {
        require(listOfNotNull(defaultFraction, portrait, landscape).all { it in 0.1f..1f }) {
            "Invalid saved panel height ratio"
        }
    }

    fun fraction(isLandscape: Boolean): Float {
        if (!rememberHeight) return defaultFraction
        return (if (isLandscape) landscape else portrait) ?: defaultFraction
    }

    fun changeDefault(value: Float): PanelPreference =
        if (defaultFraction == value) this else copy(defaultFraction = value, portrait = null, landscape = null)
}

internal object PanelWindowState {
    private const val KEY = "panel.v1"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val writes = Mutex()
    private val json = Json { ignoreUnknownKeys = true }
    var preference: PanelPreference? by mutableStateOf(null)
        private set
    val half: Boolean get() = preference?.half == true
    var editing: Boolean by mutableStateOf(false)
        internal set
    var onBack: (() -> Unit)? = null
    private var dragFraction: Float? by mutableStateOf(null)

    fun load() {
        scope.launch {
            writes.withLock {
                DebugUiPreferences.load(KEY, "{}", { json.decodeFromString<PanelPreference>(it) }) { preference = it }
            }
        }
    }

    fun save(value: PanelPreference) {
        preference = value
        scope.launch { writes.withLock { DebugUiPreferences.write(KEY, json.encodeToString(value)) } }
    }

    fun back(): Boolean {
        val action = onBack ?: return false
        action()
        return true
    }

    fun fraction(landscape: Boolean): Float = dragFraction ?: preference?.fraction(landscape) ?: 0.5f

    fun halfHeight(
        availablePx: Int,
        minimumPx: Int,
        landscape: Boolean,
    ): Int = (availablePx * fraction(landscape)).roundToInt().coerceIn(minimumPx.coerceAtMost(availablePx), availablePx)

    fun drag(fraction: Float) {
        dragFraction = fraction.coerceIn(0.1f, 1f)
    }

    fun finishDrag(landscape: Boolean) {
        val value = preference ?: return
        val fraction = dragFraction ?: return
        if (value.rememberHeight) {
            save(if (landscape) value.copy(landscape = fraction) else value.copy(portrait = fraction))
            clearDrag()
        }
    }

    fun clearDrag() {
        dragFraction = null
    }
}

internal fun loadPanelPreferences() = PanelWindowState.load()
