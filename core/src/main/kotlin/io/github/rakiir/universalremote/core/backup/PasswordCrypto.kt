package io.github.rakiir.universalremote.core.backup

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class WrongPasswordException : IllegalArgumentException("Wrong password or damaged backup")

/**
 * Password-based encryption for backups: PBKDF2-HMAC-SHA256 key derivation
 * and AES-256-GCM. Uses only the platform's javax.crypto provider, which is
 * available on every supported Android version and on the JVM.
 */
object PasswordCrypto {
    const val KDF = "PBKDF2WithHmacSHA256"
    const val CIPHER = "AES/GCM/NoPadding"
    const val DEFAULT_ITERATIONS = 600_000
    const val MIN_PASSWORD_LENGTH = 8
    private const val KEY_BITS = 256
    private const val TAG_BITS = 128
    private val random = SecureRandom()
    private val b64 = Base64.getEncoder()
    private val unb64 = Base64.getDecoder()

    fun encrypt(plaintext: ByteArray, password: CharArray, iterations: Int = DEFAULT_ITERATIONS): EncryptedPayload {
        require(password.size >= MIN_PASSWORD_LENGTH) { "Password must have at least $MIN_PASSWORD_LENGTH characters" }
        val salt = ByteArray(16).also(random::nextBytes)
        val iv = ByteArray(12).also(random::nextBytes)
        val cipher = Cipher.getInstance(CIPHER)
        cipher.init(Cipher.ENCRYPT_MODE, deriveKey(password, salt, iterations), GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(AAD)
        return EncryptedPayload(
            kdf = KDF,
            iterations = iterations,
            salt = b64.encodeToString(salt),
            cipher = CIPHER,
            iv = b64.encodeToString(iv),
            ciphertext = b64.encodeToString(cipher.doFinal(plaintext)),
        )
    }

    fun decrypt(payload: EncryptedPayload, password: CharArray): ByteArray {
        require(payload.kdf == KDF && payload.cipher == CIPHER) { "Unsupported backup encryption" }
        require(payload.iterations in 10_000..10_000_000) { "Unsupported key derivation parameters" }
        val cipher = Cipher.getInstance(CIPHER)
        cipher.init(
            Cipher.DECRYPT_MODE,
            deriveKey(password, unb64.decode(payload.salt), payload.iterations),
            GCMParameterSpec(TAG_BITS, unb64.decode(payload.iv)),
        )
        cipher.updateAAD(AAD)
        return try {
            cipher.doFinal(unb64.decode(payload.ciphertext))
        } catch (e: AEADBadTagException) {
            throw WrongPasswordException()
        }
    }

    private fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, iterations, KEY_BITS)
        try {
            val bytes = SecretKeyFactory.getInstance(KDF).generateSecret(spec).encoded
            return SecretKeySpec(bytes, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    private val AAD = "universal-remote-credentials-v1".toByteArray()
}
