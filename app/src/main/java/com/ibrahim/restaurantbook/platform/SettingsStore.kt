package com.ibrahim.restaurantbook.platform

import android.content.Context

/** Small app settings kept in SharedPreferences. */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var remindersEnabled: Boolean
        get() = prefs.getBoolean("reminders", true)
        set(value) = prefs.edit().putBoolean("reminders", value).apply()

    var salariesHidden: Boolean
        get() = prefs.getBoolean("hide_salaries", false)
        set(value) = prefs.edit().putBoolean("hide_salaries", value).apply()

    var arabicDigits: Boolean
        get() = prefs.getBoolean("arabic_digits", true)
        set(value) = prefs.edit().putBoolean("arabic_digits", value).apply()

    /** "SYSTEM", "LIGHT" or "DARK". */
    var themeMode: String
        get() = prefs.getString("theme_mode", "SYSTEM") ?: "SYSTEM"
        set(value) = prefs.edit().putString("theme_mode", value).apply()

    /** "GEMINI" (free key, the default) or "CLAUDE" (paid key): which service reads photos. */
    var readerProvider: String
        get() = prefs.getString("reader_provider", "GEMINI") ?: "GEMINI"
        set(value) = prefs.edit().putString("reader_provider", value).apply()

    /** Free Gemini API key from Google AI Studio. Stays on this phone. */
    var geminiKey: String
        get() = prefs.getString("gemini_key", "") ?: ""
        set(value) = prefs.edit().putString("gemini_key", value.trim()).apply()

    /** Claude API key used to read photos of invoices and daily sheets. Stays on this phone. */
    var claudeKey: String
        get() = prefs.getString("claude_key", "") ?: ""
        set(value) = prefs.edit().putString("claude_key", value.trim()).apply()

    /** Last commission % used per delivery app, offered again next time. */
    fun commissionFor(app: String): Double? =
        prefs.getFloat("commission_$app", -1f).takeIf { it >= 0 }?.toDouble()

    fun setCommission(app: String, percent: Double) =
        prefs.edit().putFloat("commission_$app", percent.toFloat()).apply()
}
