package com.miniocean404.sdk.player

import android.content.SharedPreferences

/** 绑定宿主的持久化设置；写盘失败应直接报告，不能把内存值当作已保存。 */
public class SharedPreferencesPlayerKv(
    private val preferences: SharedPreferences,
) : PlayerKv.Backend {
    override fun <T> put(
        key: String,
        value: T?,
    ): Boolean {
        val editor = preferences.edit()
        when (value) {
            null -> editor.remove(key)
            is String -> editor.putString(key, value)
            is Boolean -> editor.putBoolean(key, value)
            is Int -> editor.putInt(key, value)
            is Long -> editor.putLong(key, value)
            is Float -> editor.putFloat(key, value)
            else -> throw IllegalArgumentException("播放器设置类型不受支持：key=$key, type=${value::class.java.name}")
        }
        check(editor.commit()) { "无法保存播放器设置：key=$key" }
        return true
    }

    @Suppress("UNCHECKED_CAST")
    override fun <T> get(
        key: String,
        defaultValue: T,
    ): T = if (preferences.contains(key)) preferences.all[key] as T else defaultValue

    @Suppress("UNCHECKED_CAST")
    override fun <T> get(key: String): T? = preferences.all[key] as T?

    override fun contains(key: String): Boolean = preferences.contains(key)

    override fun delete(key: String) {
        check(preferences.edit().remove(key).commit()) { "无法删除播放器设置：key=$key" }
    }

    override fun keys(prefix: String): List<String> = preferences.all.keys.filter { it.startsWith(prefix) }
}
