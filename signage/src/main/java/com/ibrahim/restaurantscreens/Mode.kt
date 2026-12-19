package com.ibrahim.restaurantscreens

import android.content.Context

/** Whether this device is a display in the restaurant or the owner's phone. */
enum class Mode { NONE, PLAYER, CONTROLLER }

object ModeStore {
    private fun prefs(c: Context) = c.getSharedPreferences("mode", Context.MODE_PRIVATE)

    fun get(c: Context): Mode =
        runCatching { Mode.valueOf(prefs(c).getString("mode", null) ?: "NONE") }.getOrDefault(Mode.NONE)

    fun set(c: Context, mode: Mode) {
        prefs(c).edit().putString("mode", mode.name).apply()
    }
}
