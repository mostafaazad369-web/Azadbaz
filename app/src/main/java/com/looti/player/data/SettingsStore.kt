package com.looti.player.data

import android.content.Context
import android.util.Base64
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

private val Context.settingsDataStore by preferencesDataStore(name = "looti_settings")

class SettingsStore(private val context: Context) {
    private val ageConfirmedKey = booleanPreferencesKey("age_confirmed")
    private val adminPinHashKey = stringPreferencesKey("admin_pin_hash")

    val ageConfirmed: Flow<Boolean> = context.settingsDataStore.data.map { it[ageConfirmedKey] ?: false }

    suspend fun setAgeConfirmed(confirmed: Boolean) {
        context.settingsDataStore.edit { it[ageConfirmedKey] = confirmed }
    }

    val hasAdminPin: Flow<Boolean> = context.settingsDataStore.data.map {
        !it[adminPinHashKey].isNullOrBlank()
    }

    suspend fun setAdminPin(pin: String) {
        require(pin.matches(Regex("[0-9]{6,12}"))) { "PIN must contain 6 to 12 digits" }
        val encoded = withContext(Dispatchers.Default) {
            val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
            val derived = pbkdf2HmacSha256(pin.toByteArray(Charsets.UTF_8), salt, ITERATIONS, KEY_BITS / 8)
            listOf(
                FORMAT,
                ITERATIONS.toString(),
                Base64.encodeToString(salt, Base64.NO_WRAP),
                Base64.encodeToString(derived, Base64.NO_WRAP)
            ).joinToString("$")
        }
        context.settingsDataStore.edit { it[adminPinHashKey] = encoded }
    }

    suspend fun verifyAdminPin(pin: String): Boolean {
        if (pin.length !in 6..12 || pin.any { it !in '0'..'9' }) return false
        val encoded = context.settingsDataStore.data.first()[adminPinHashKey] ?: return false
        val parts = encoded.split("$")
        if (parts.size != 4 || parts[0] != FORMAT) return false
        val iterations = parts[1].toIntOrNull() ?: return false
        if (iterations !in MIN_ITERATIONS..MAX_ITERATIONS) return false
        return runCatching {
            val salt = Base64.decode(parts[2], Base64.NO_WRAP)
            val expected = Base64.decode(parts[3], Base64.NO_WRAP)
            if (salt.size != SALT_BYTES || expected.size != KEY_BITS / 8) return false
            val actual = withContext(Dispatchers.Default) {
                pbkdf2HmacSha256(pin.toByteArray(Charsets.UTF_8), salt, iterations, expected.size)
            }
            MessageDigest.isEqual(expected, actual)
        }.getOrDefault(false)
    }

    private fun pbkdf2HmacSha256(password: ByteArray, salt: ByteArray, iterations: Int, outputBytes: Int): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(password, "HmacSHA256"))
        val hLen = mac.macLength
        val blocks = (outputBytes + hLen - 1) / hLen
        val output = ByteArray(blocks * hLen)
        for (block in 1..blocks) {
            val counter = byteArrayOf(
                (block ushr 24).toByte(), (block ushr 16).toByte(),
                (block ushr 8).toByte(), block.toByte()
            )
            mac.update(salt)
            var u = mac.doFinal(counter)
            val t = u.clone()
            for (i in 1 until iterations) {
                u = mac.doFinal(u)
                for (j in t.indices) t[j] = (t[j].toInt() xor u[j].toInt()).toByte()
            }
            System.arraycopy(t, 0, output, (block - 1) * hLen, hLen)
        }
        return output.copyOf(outputBytes)
    }

    private companion object {
        const val FORMAT = "pbkdf2-sha256"
        const val ITERATIONS = 120_000
        const val MIN_ITERATIONS = 50_000
        const val MAX_ITERATIONS = 1_000_000
        const val SALT_BYTES = 16
        const val KEY_BITS = 256
    }
}
