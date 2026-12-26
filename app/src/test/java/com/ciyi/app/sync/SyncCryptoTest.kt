package com.ciyi.app.sync

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** 云同步骨架：端到端加密信封/PBKDF2/密码策略（仅 JVM，无 Android/网络依赖）。 */
class SyncCryptoTest {

    private val password = "correct-horse-battery".toCharArray()

    @Test fun encryptDecryptRoundTripWithFreshSaltAndIv() {
        val plain = """{"schemaVersion":13,"banks":[],"note":"学习数据"}""".toByteArray(Charsets.UTF_8)
        val e1 = SyncCrypto.encrypt(password, plain)
        val e2 = SyncCrypto.encrypt(password, plain)
        assertArrayEquals(plain, SyncCrypto.decrypt(password, e1))
        assertFalse("每次加密应使用新随机盐/IV", e1.contentEquals(e2))
        assertEquals(SyncCrypto.MAGIC, String(e1, 0, 8, Charsets.US_ASCII))
        val header = SyncCrypto.parseHeader(e1)
        assertEquals(SyncCrypto.VERSION, header.version)
        assertEquals(SyncCrypto.DEFAULT_ITERATIONS, header.iterations)
        assertEquals(SyncCrypto.SALT_BYTES, header.salt.size)
        assertEquals(SyncCrypto.IV_BYTES, header.iv.size)
        assertEquals("AES-GCM 128-bit 标签占 16 字节", plain.size + 16, e1.size - header.ciphertextOffset)
        assertFalse("密文不得包含明文片段", String(e1, 0, e1.size, Charsets.ISO_8859_1).contains("schemaVersion"))
    }

    @Test fun wrongPasswordAndTamperingRejectedUniformly() {
        val envelope = SyncCrypto.encrypt(password, "secret-learning-data".toByteArray())
        val wrong = assertThrows(SyncCryptoException::class.java) {
            SyncCrypto.decrypt("wrong-password".toCharArray(), envelope)
        }
        assertEquals("同步密码错误或数据已损坏", wrong.message)

        // 篡改密文/标签
        val t1 = envelope.copyOf().also { it[it.size - 1] = (it[it.size - 1].toInt() xor 1).toByte() }
        assertThrows(SyncCryptoException::class.java) { SyncCrypto.decrypt(password, t1) }
        // 篡改 IV
        val ivOffset = SyncEnvelopeHeader.HEADER_PREFIX_BYTES + SyncCrypto.SALT_BYTES
        val t2 = envelope.copyOf().also { it[ivOffset] = (it[ivOffset].toInt() xor 1).toByte() }
        assertThrows(SyncCryptoException::class.java) { SyncCrypto.decrypt(password, t2) }
        // 篡改盐（影响派生密钥 + AAD）
        val saltOffset = 8 + 1 + 4 + 1
        val t3 = envelope.copyOf().also { it[saltOffset] = (it[saltOffset].toInt() xor 1).toByte() }
        assertThrows(SyncCryptoException::class.java) { SyncCrypto.decrypt(password, t3) }
        // 篡改迭代次数（超出范围/改变 AAD）
        val t4 = envelope.copyOf().also { it[12] = (it[12].toInt() xor 1).toByte() }
        assertThrows(SyncCryptoException::class.java) { SyncCrypto.decrypt(password, t4) }
        // 篡改魔数/版本/截断
        val badMagic = envelope.copyOf().also { it[0] = 'X'.code.toByte() }
        assertThrows(SyncCryptoException::class.java) { SyncCrypto.decrypt(password, badMagic) }
        val badVersion = envelope.copyOf().also { it[8] = 2 }
        assertThrows(SyncCryptoException::class.java) { SyncCrypto.decrypt(password, badVersion) }
        assertThrows(SyncCryptoException::class.java) { SyncCrypto.decrypt(password, envelope.copyOf(envelope.size - 8)) }
        assertThrows(SyncCryptoException::class.java) { SyncCrypto.decrypt(password, ByteArray(0)) }
        assertThrows(SyncCryptoException::class.java) { SyncCrypto.parseHeader(ByteArray(10)) }
    }

    @Test fun keyDerivationIsDeterministicAndBoundToSaltAndIterations() {
        val salt = ByteArray(16) { it.toByte() }
        val k1 = SyncCrypto.deriveKey(password, salt, 100_000)
        val k2 = SyncCrypto.deriveKey(password, salt, 100_000)
        assertArrayEquals(k1, k2)
        assertEquals(32, k1.size)
        assertFalse(k1.contentEquals(SyncCrypto.deriveKey(password, ByteArray(16) { (it + 1).toByte() }, 100_000)))
        assertFalse(k1.contentEquals(SyncCrypto.deriveKey(password, salt, 120_000)))
        val custom = SyncCrypto.encrypt(password, "x".repeat(100).toByteArray(), iterations = 100_000)
        assertEquals(100_000, SyncCrypto.parseHeader(custom).iterations)
        assertArrayEquals("x".repeat(100).toByteArray(), SyncCrypto.decrypt(password, custom))
    }

    @Test fun invalidParametersRejected() {
        assertThrows(IllegalArgumentException::class.java) { SyncCrypto.deriveKey(password, ByteArray(8), 100_000) }
        assertThrows(IllegalArgumentException::class.java) { SyncCrypto.deriveKey(password, ByteArray(16), 50_000) }
        assertThrows(IllegalArgumentException::class.java) { SyncCrypto.encrypt(password, ByteArray(1), iv = ByteArray(8)) }
        assertThrows(IllegalArgumentException::class.java) { SyncCrypto.encrypt(password, ByteArray(1), iterations = 10) }
    }

    @Test fun syncPasswordPolicyRequiresLengthAndVariety() {
        assertTrue(SyncPasswordPolicy.check("short".toCharArray()) is SyncPasswordVerdict.Rejected)
        assertTrue(SyncPasswordPolicy.check("aaaaaaaa".toCharArray()) is SyncPasswordVerdict.Rejected)
        assertTrue(SyncPasswordPolicy.check("abcdefgh".toCharArray()) is SyncPasswordVerdict.Rejected)
        assertEquals(SyncPasswordVerdict.Accepted(SyncPasswordVerdict.Strength.BASIC), SyncPasswordPolicy.check("abcd1234".toCharArray()))
        assertEquals(SyncPasswordVerdict.Accepted(SyncPasswordVerdict.Strength.STRONG), SyncPasswordPolicy.check("my-diary-pass".toCharArray()))
        assertEquals(SyncPasswordVerdict.Accepted(SyncPasswordVerdict.Strength.BASIC), SyncPasswordPolicy.check("longlowercasephrase".toCharArray()))
    }
}
