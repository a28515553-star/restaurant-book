package com.ibrahim.restaurantbook.platform

import android.content.Context
import java.security.MessageDigest
import java.security.SecureRandom

/** The optional PIN (stored salted and hashed) and fingerprint setting. */
class AppLock(context: Context) {
    private val prefs = context.getSharedPreferences("lock", Context.MODE_PRIVATE)

    val hasPin: Boolean get() = prefs.contains(KEY_HASH)
    var biometric: Boolean
        get() = prefs.getBoolean(KEY_BIO, false)
        set(value) = prefs.edit().putBoolean(KEY_BIO, value).apply()

    fun setPin(pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        prefs.edit().putString(KEY_SALT, salt).putString(KEY_HASH, hash(salt, pin)).apply()
    }

    fun clear() = prefs.edit().remove(KEY_HASH).remove(KEY_SALT).remove(KEY_BIO).apply()

    fun check(pin: String): Boolean {
        val salt = prefs.getString(KEY_SALT, null) ?: return false
        return prefs.getString(KEY_HASH, null) == hash(salt, pin)
    }

    private fun hash(salt: String, pin: String): String =
        MessageDigest.getInstance("SHA-256").digest((salt + pin).toByteArray()).joinToString("") { "%02x".format(it) }

    private companion object {
        const val KEY_HASH = "pin_hash"
        const val KEY_SALT = "pin_salt"
        const val KEY_BIO = "biometric"
    }
}
