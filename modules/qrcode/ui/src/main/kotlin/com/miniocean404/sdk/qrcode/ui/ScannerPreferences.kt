package com.miniocean404.sdk.qrcode.ui

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.miniocean404.sdk.qrcode.ScanCode
import com.miniocean404.sdk.qrcode.ScanEngine
import com.miniocean404.sdk.qrcode.scanEngines
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray

internal object ScannerPreferences {
    private val engine = stringPreferencesKey("engine")
    private val source = stringPreferencesKey("source")
    private val enabled = booleanPreferencesKey("history_enabled")
    private val records = stringPreferencesKey("history")
    private var instance: androidx.datastore.core.DataStore<Preferences>? = null

    @Synchronized
    private fun store(context: Context): androidx.datastore.core.DataStore<Preferences> {
        val app = context.applicationContext
        return instance ?: PreferenceDataStoreFactory
            .create {
                app.noBackupFilesDir.resolve("scanner.preferences_pb")
            }.also { instance = it }
    }

    fun preferences(context: Context) =
        store(context).data.map {
            Settings(it[engine], it[source], it[enabled] ?: true, it[records])
        }

    suspend fun select(
        context: Context,
        id: String,
    ) = store(context).edit { it[engine] = id }

    suspend fun selectSource(
        context: Context,
        id: String,
    ) = store(context).edit { it[source] = id }

    suspend fun enableHistory(
        context: Context,
        value: Boolean,
    ) = store(context).edit { it[enabled] = value }

    suspend fun record(
        context: Context,
        code: ScanCode,
    ) = store(context).edit {
        if (it[enabled] == false) return@edit
        val history = JSONArray(it[records] ?: "[]")
        history.put(JSONArray().put(code.text).put(code.format))
        it[records] = history.toString()
    }

    suspend fun remove(
        context: Context,
        index: Int?,
    ) = store(context).edit {
        if (index == null) {
            it.remove(records)
        } else {
            val history = JSONArray(it[records] ?: "[]")
            history.remove(index)
            it[records] = history.toString()
        }
    }
}

internal data class Settings(
    val engineId: String?,
    val sourceId: String?,
    val historyEnabled: Boolean,
    val history: String?,
) {
    fun codes(): List<ScanCode> {
        val array = JSONArray(history ?: "[]")
        return List(array.length()) {
            val code = array.getJSONArray(it)
            ScanCode(code.getString(0), code.getString(1), 0.5f, 0.5f)
        }
    }
}

public suspend fun selectedScanEngine(
    context: Context,
    engines: List<ScanEngine> = scanEngines,
): ScanEngine {
    require(engines.isNotEmpty())
    val id = ScannerPreferences.preferences(context).first().engineId
    return engines.firstOrNull { it.id == id } ?: engines.first()
}
