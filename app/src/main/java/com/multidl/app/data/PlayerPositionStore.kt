package com.multidl.app.data

import android.content.Context

object PlayerPositionStore {
    private const val PREF_NAME = "multidl_player_positions"

    fun savePosition(context: Context, key: String, positionMs: Long, durationMs: Long) {
        if (key.isBlank()) return
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        // إذا وصل الفيديو لآخر 5 ثواني أو 96% نمسح الموضع ليبدأ من الأول المرة القادمة
        val nearEnd = durationMs > 10_000L && (durationMs - positionMs < 5_000L || positionMs > durationMs * 0.96)
        if (nearEnd || positionMs < 2_000L) {
            prefs.edit().remove(key).apply()
        } else {
            prefs.edit().putLong(key, positionMs).apply()
        }
    }

    fun getPosition(context: Context, key: String): Long {
        if (key.isBlank()) return 0L
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getLong(key, 0L)
            .coerceAtLeast(0L)
    }
}
