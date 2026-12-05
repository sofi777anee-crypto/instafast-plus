package rocks.instafast.plus

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Stores only an encrypted verifier; the PIN itself is never persisted. */
class SecurePinStore(private val context: android.content.Context) {
    private val prefs = context.getSharedPreferences("security", android.content.Context.MODE_PRIVATE)
    private val alias = "instafast_pin_key"
    private val transformation = "AES/GCM/NoPadding"

    fun isEnabled(): Boolean = prefs.getBoolean("enabled", false) && prefs.contains("verifier")

    fun setPin(pin: String) {
        require(pin.length in 4..8 && pin.all(Char::isDigit)) { "PIN must contain 4-8 digits" }
        val verifier = encrypt(pin.toByteArray(StandardCharsets.UTF_8))
        prefs.edit().putString("verifier", verifier).putBoolean("enabled", true).apply()
    }

    fun clearPin() {
        prefs.edit().remove("verifier").putBoolean("enabled", false).apply()
    }

    fun matches(pin: String): Boolean = runCatching {
        decrypt(prefs.getString("verifier", null)!!).toString(StandardCharsets.UTF_8) == pin
    }.getOrDefault(false)

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setUserAuthenticationRequired(false)
                .build()
        )
        return generator.generateKey()
    }

    private fun encrypt(value: ByteArray): String {
        val cipher = Cipher.getInstance(transformation)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val packed = cipher.iv + cipher.doFinal(value)
        return Base64.encodeToString(packed, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): ByteArray {
        val packed = Base64.decode(encoded, Base64.NO_WRAP)
        require(packed.size > 12)
        val cipher = Cipher.getInstance(transformation)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, packed.copyOfRange(0, 12)))
        return cipher.doFinal(packed.copyOfRange(12, packed.size))
    }
}
