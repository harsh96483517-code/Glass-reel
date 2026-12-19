package com.harsh.glassreels.data

import android.content.Context
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

enum class LockMethod { None, Pin, Pattern }

/**
 * Stores only a salted PBKDF2 hash of the PIN / pattern. The raw secret is never saved.
 * Fingerprint is handled by the system BiometricPrompt; this class only remembers the preference.
 */
class AuthManager(context: Context) {
    private val p = context.getSharedPreferences("auth", Context.MODE_PRIVATE)

    var method by mutableStateOf(LockMethod.entries.getOrElse(p.getInt("method", 0)) { LockMethod.None }); private set
    var biometric by mutableStateOf(p.getBoolean("bio", false)); private set
    val configured: Boolean get() = method != LockMethod.None

    private var failures = 0
    private var lockedUntil = 0L

    /** Seconds left in the temporary lock-out after repeated wrong attempts (0 = none). */
    fun lockoutSeconds(): Int = ((lockedUntil - System.currentTimeMillis()) / 1000).toInt().coerceAtLeast(0) + if (lockedUntil > System.currentTimeMillis()) 1 else 0

    private fun hash(secret: String, salt: ByteArray): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(secret.toCharArray(), salt, 120_000, 256)).encoded

    fun setSecret(m: LockMethod, secret: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        p.edit()
            .putInt("method", m.ordinal)
            .putString("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("hash", Base64.encodeToString(hash(secret, salt), Base64.NO_WRAP))
            .apply()
        method = m
        failures = 0
    }

    fun verify(secret: String): Boolean {
        if (!configured || lockoutSeconds() > 0) return false
        val salt = Base64.decode(p.getString("salt", "") ?: "", Base64.NO_WRAP)
        val expected = Base64.decode(p.getString("hash", "") ?: "", Base64.NO_WRAP)
        val ok = MessageDigest.isEqual(hash(secret, salt), expected)
        if (ok) failures = 0 else if (++failures >= 5) { lockedUntil = System.currentTimeMillis() + 30_000; failures = 0 }
        return ok
    }

    fun updateBiometric(on: Boolean) { biometric = on; p.edit().putBoolean("bio", on).apply() }

    fun disable() {
        p.edit().clear().apply()
        method = LockMethod.None; biometric = false
    }
}
