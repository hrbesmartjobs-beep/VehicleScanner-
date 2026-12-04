package com.vehiclescanner.data

import android.content.Context
import android.os.Build
import android.os.SystemClock
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Offline app lock: a 4–6 digit PIN (stored only as a salted SHA-256 hash) and optional fingerprint.
 * After 5 wrong PINs the pad is blocked for 30 s, doubling each time.
 */
class AppLock(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("app_lock", Context.MODE_PRIVATE)

    val enabled: Boolean get() = prefs.getString("pin_hash", null) != null
    var biometricEnabled: Boolean
        get() = enabled && prefs.getBoolean("biometric", false)
        set(v) { prefs.edit().putBoolean("biometric", v).apply() }

    /** Fingerprint is offered on Android 9+ when the phone has one enrolled. */
    fun biometricAvailable(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            BiometricManager.from(app).canAuthenticate(BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS

    fun setPin(pin: String) {
        require(pin.length in 4..6 && pin.all { it.isDigit() })
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        prefs.edit().putString("salt", salt).putString("pin_hash", hash(salt, pin))
            .putInt("pin_len", pin.length).putInt("fails", 0).putInt("blocks", 0).putLong("block_until_wall", 0).apply()
    }

    fun disable() { prefs.edit().clear().apply() }

    /** Milliseconds until the PIN pad can be used again (0 = now). */
    fun blockedForMs(): Long = (prefs.getLong("block_until_wall", 0) - System.currentTimeMillis()).coerceAtLeast(0)

    fun check(pin: String): Boolean {
        if (blockedForMs() > 0) return false
        val salt = prefs.getString("salt", null) ?: return false
        val ok = hash(salt, pin) == prefs.getString("pin_hash", null)
        if (ok) { prefs.edit().putInt("fails", 0).putInt("blocks", 0).apply(); return true }
        val fails = prefs.getInt("fails", 0) + 1
        if (fails >= 5) {
            val blocks = prefs.getInt("blocks", 0) + 1
            prefs.edit().putInt("fails", 0).putInt("blocks", blocks)
                .putLong("block_until_wall", System.currentTimeMillis() + 30_000L * (1L shl (blocks - 1).coerceAtMost(6))).apply()
        } else prefs.edit().putInt("fails", fails).apply()
        return false
    }

    /** The PIN pad submits automatically once the typed PIN has the saved length. */
    fun checkLengthMatches(pin: String) = pin.length == prefs.getInt("pin_len", 4)

    fun attemptsLeft(): Int = 5 - prefs.getInt("fails", 0)

    // ---- re-lock after the app has been in the background for a while
    private var backgroundAt = 0L
    fun onBackground() { backgroundAt = SystemClock.elapsedRealtime() }
    fun shouldRelock(): Boolean = enabled && backgroundAt > 0 && SystemClock.elapsedRealtime() - backgroundAt > RELOCK_AFTER_MS

    private fun hash(salt: String, pin: String): String =
        MessageDigest.getInstance("SHA-256").digest((salt + pin).toByteArray()).joinToString("") { "%02x".format(it) }

    companion object { const val RELOCK_AFTER_MS = 2 * 60_000L }
}
