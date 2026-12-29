package `in`.enterweb.slinger.core.data.backup

import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.security.Security
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class SlingerBackupSecurityTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun setupBouncyCastle() {
            Security.removeProvider("BC")
            Security.insertProviderAt(BouncyCastleProvider(), 1)
        }
    }

    private fun deriveKeyArgon2id(passphrase: CharArray, salt: ByteArray): ByteArray {
        val builder = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
            .withVersion(Argon2Parameters.ARGON2_VERSION_13)
            .withIterations(2)
            .withMemoryAsKB(16384) // 16MB in test
            .withParallelism(1)
            .withSalt(salt)
        val generator = Argon2BytesGenerator()
        generator.init(builder.build())
        val key = ByteArray(32)
        val passBytes = passphrase.map { it.code.toByte() }.toByteArray()
        try {
            generator.generateBytes(passBytes, key, 0, key.size)
        } finally {
            passBytes.fill(0)
        }
        return key
    }

    private fun deriveKeyPbkdf2(passphrase: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(passphrase, salt, 10_000, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return factory.generateSecret(spec).encoded
    }

    @Test
    fun testArgon2idKeyDerivationProduces32Bytes() {
        val salt = ByteArray(16) { 0x42.toByte() }
        val pass = "SuperSecretPassphrase123!".toCharArray()

        val key = deriveKeyArgon2id(pass, salt)
        assertEquals(32, key.size)

        // Deterministic check
        val key2 = deriveKeyArgon2id(pass, salt)
        assertArrayEquals(key, key2)
    }

    @Test
    fun testAesGcmRoundTripWithAad() {
        val salt = ByteArray(16).apply { SecureRandom().nextBytes(this) }
        val nonce = ByteArray(12).apply { SecureRandom().nextBytes(this) }
        val passphrase = "MasterBackupPassphrase99!".toCharArray()

        val keyBytes = deriveKeyArgon2id(passphrase, salt)
        val secretKey = SecretKeySpec(keyBytes, "AES")

        val headerAad = "{\"magic\":\"SLGRBK1\",\"version\":1}".toByteArray(Charsets.UTF_8)
        val plaintext = "{\"workspaces\":[{\"id\":\"ws_test\",\"name\":\"Dallas Lab\"}]}".toByteArray(Charsets.UTF_8)

        // 1. Encrypt
        val encryptCipher = Cipher.getInstance("AES/GCM/NoPadding")
        encryptCipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(128, nonce))
        encryptCipher.updateAAD(headerAad)
        val ciphertext = encryptCipher.doFinal(plaintext)

        assertNotNull(ciphertext)
        assertTrue(ciphertext.size > plaintext.size)

        // 2. Decrypt with correct key & AAD
        val decryptCipher = Cipher.getInstance("AES/GCM/NoPadding")
        decryptCipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, nonce))
        decryptCipher.updateAAD(headerAad)
        val decrypted = decryptCipher.doFinal(ciphertext)

        assertEquals(String(plaintext, Charsets.UTF_8), String(decrypted, Charsets.UTF_8))
    }

    @Test
    fun testAadTamperDetectionRejectsDecryption() {
        val salt = ByteArray(16).apply { SecureRandom().nextBytes(this) }
        val nonce = ByteArray(12).apply { SecureRandom().nextBytes(this) }
        val passphrase = "MasterBackupPassphrase99!".toCharArray()

        val keyBytes = deriveKeyArgon2id(passphrase, salt)
        val secretKey = SecretKeySpec(keyBytes, "AES")

        val headerAad = "{\"magic\":\"SLGRBK1\",\"version\":1}".toByteArray(Charsets.UTF_8)
        val tamperedHeaderAad = "{\"magic\":\"SLGRBK1\",\"version\":2}".toByteArray(Charsets.UTF_8)
        val plaintext = "Secret payload".toByteArray(Charsets.UTF_8)

        // Encrypt with original header AAD
        val encryptCipher = Cipher.getInstance("AES/GCM/NoPadding")
        encryptCipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(128, nonce))
        encryptCipher.updateAAD(headerAad)
        val ciphertext = encryptCipher.doFinal(plaintext)

        // Decrypt with tampered header AAD -> must fail with AEADBadTagException
        val decryptCipher = Cipher.getInstance("AES/GCM/NoPadding")
        decryptCipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, nonce))
        decryptCipher.updateAAD(tamperedHeaderAad)

        assertThrows(AEADBadTagException::class.java) {
            decryptCipher.doFinal(ciphertext)
        }
    }

    @Test
    fun testWrongPassphraseRejectsDecryption() {
        val salt = ByteArray(16).apply { SecureRandom().nextBytes(this) }
        val nonce = ByteArray(12).apply { SecureRandom().nextBytes(this) }
        val correctPass = "CorrectPassphrase123!".toCharArray()
        val wrongPass = "WrongPassphrase999!".toCharArray()

        val correctKey = deriveKeyArgon2id(correctPass, salt)
        val wrongKey = deriveKeyArgon2id(wrongPass, salt)

        val headerAad = "SLGRBK1-AAD".toByteArray(Charsets.UTF_8)
        val plaintext = "Top secret credentials".toByteArray(Charsets.UTF_8)

        val encryptCipher = Cipher.getInstance("AES/GCM/NoPadding")
        encryptCipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(correctKey, "AES"), GCMParameterSpec(128, nonce))
        encryptCipher.updateAAD(headerAad)
        val ciphertext = encryptCipher.doFinal(plaintext)

        val decryptCipher = Cipher.getInstance("AES/GCM/NoPadding")
        decryptCipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(wrongKey, "AES"), GCMParameterSpec(128, nonce))
        decryptCipher.updateAAD(headerAad)

        assertThrows(AEADBadTagException::class.java) {
            decryptCipher.doFinal(ciphertext)
        }
    }
}
