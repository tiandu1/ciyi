package com.ciyi.app.sync

import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** 端到端加密错误（统一不外泄底层细节；消息不区分「密码错」与「数据损坏」）。 */
class SyncCryptoException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** 加密信封头（无需密码即可读取：版本/KDF 参数/盐/IV，用于新设备输入同步密码后派生密钥）。 */
class SyncEnvelopeHeader(
    val version: Int,
    val iterations: Int,
    val salt: ByteArray,
    val iv: ByteArray,
) {
    val ciphertextOffset: Int get() = HEADER_PREFIX_BYTES + salt.size + iv.size

    companion object {
        const val HEADER_PREFIX_BYTES = 8 + 1 + 4 + 1 + 1 // magic + version + iterations + saltLen + ivLen
    }
}

/**
 * 云同步端到端加密（v1 设计草案的可运行骨架；仅用 JDK/Android 自带 javax.crypto，无新依赖）：
 * - 密钥派生：PBKDF2-HMAC-SHA256，210,000 次迭代，256-bit 密钥；盐 16B（随信封携带，同一用户跨次同步稳定）。
 * - 加密：AES-256-GCM，12B 随机 IV，128-bit 认证标签；AAD 绑定 头部（magic 之外 version+iterations+salt），防参数降级/篡改。
 * - 信封字节布局（大端）：`magic "CIYISYNC"(8) | version u8(1) | iterations u32(4) | saltLen u8(1) | salt | ivLen u8(1) | iv | ciphertext||tag`
 */
object SyncCrypto {
    const val MAGIC = "CIYISYNC"
    const val VERSION = 1
    const val DEFAULT_ITERATIONS = 210_000
    const val MIN_ITERATIONS = 100_000
    const val MAX_ITERATIONS = 2_000_000
    const val SALT_BYTES = 16
    const val IV_BYTES = 12
    const val KEY_BITS = 256
    const val TAG_BITS = 128
    const val MAX_ENVELOPE_BYTES = 64 * 1024 * 1024 + 4096

    private val rng = SecureRandom()

    fun randomBytes(size: Int): ByteArray = ByteArray(size).also { rng.nextBytes(it) }

    fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int = DEFAULT_ITERATIONS): ByteArray {
        require(salt.size == SALT_BYTES) { "salt 必须 $SALT_BYTES 字节" }
        require(iterations in MIN_ITERATIONS..MAX_ITERATIONS) { "iterations 越界" }
        val spec = PBEKeySpec(password, salt, iterations, KEY_BITS)
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    fun encrypt(
        password: CharArray,
        plaintext: ByteArray,
        salt: ByteArray = randomBytes(SALT_BYTES),
        iv: ByteArray = randomBytes(IV_BYTES),
        iterations: Int = DEFAULT_ITERATIONS,
    ): ByteArray {
        require(salt.size == SALT_BYTES) { "salt 必须 $SALT_BYTES 字节" }
        require(iv.size == IV_BYTES) { "iv 必须 $IV_BYTES 字节" }
        require(iterations in MIN_ITERATIONS..MAX_ITERATIONS) { "iterations 越界" }
        val ciphertext = try {
            val key = deriveKey(password, salt, iterations)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, iv))
            cipher.updateAAD(aad(iterations, salt))
            cipher.doFinal(plaintext)
        } catch (e: GeneralSecurityException) {
            throw SyncCryptoException("同步加密失败", e)
        }
        val out = ByteArray(8 + 1 + 4 + 1 + salt.size + 1 + iv.size + ciphertext.size)
        var p = 0
        MAGIC.toByteArray(Charsets.US_ASCII).copyInto(out, p); p += 8
        out[p++] = VERSION.toByte()
        writeInt(out, p, iterations); p += 4
        out[p++] = salt.size.toByte()
        salt.copyInto(out, p); p += salt.size
        out[p++] = iv.size.toByte()
        iv.copyInto(out, p); p += iv.size
        ciphertext.copyInto(out, p)
        if (out.size > MAX_ENVELOPE_BYTES) throw SyncCryptoException("备份包超过云同步上限")
        return out
    }

    fun parseHeader(envelope: ByteArray): SyncEnvelopeHeader {
        if (envelope.size < SyncEnvelopeHeader.HEADER_PREFIX_BYTES) throw SyncCryptoException("同步文件格式无效")
        val magic = String(envelope, 0, 8, Charsets.US_ASCII)
        if (magic != MAGIC) throw SyncCryptoException("同步文件格式无效")
        val version = envelope[8].toInt() and 0xff
        if (version != VERSION) throw SyncCryptoException("不支持的同步文件版本")
        val iterations = readInt(envelope, 9)
        if (iterations !in MIN_ITERATIONS..MAX_ITERATIONS) throw SyncCryptoException("同步文件 KDF 参数无效")
        val saltLen = envelope[13].toInt() and 0xff
        if (saltLen != SALT_BYTES) throw SyncCryptoException("同步文件盐长度无效")
        var p = 14
        if (envelope.size < p + saltLen + 1) throw SyncCryptoException("同步文件格式无效")
        val salt = envelope.copyOfRange(p, p + saltLen); p += saltLen
        val ivLen = envelope[p++].toInt() and 0xff
        if (ivLen != IV_BYTES) throw SyncCryptoException("同步文件 IV 长度无效")
        if (envelope.size < p + ivLen + 16) throw SyncCryptoException("同步文件内容不完整")
        val iv = envelope.copyOfRange(p, p + ivLen)
        return SyncEnvelopeHeader(version, iterations, salt, iv)
    }

    fun decrypt(password: CharArray, envelope: ByteArray): ByteArray {
        if (envelope.size > MAX_ENVELOPE_BYTES) throw SyncCryptoException("同步文件超过上限")
        val header = parseHeader(envelope)
        val offset = header.ciphertextOffset
        if (envelope.size < offset + 16) throw SyncCryptoException("同步文件内容不完整")
        val ciphertext = envelope.copyOfRange(offset, envelope.size)
        return try {
            val key = deriveKey(password, header.salt, header.iterations)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, header.iv))
            cipher.updateAAD(aad(header.iterations, header.salt))
            cipher.doFinal(ciphertext)
        } catch (e: AEADBadTagException) {
            throw SyncCryptoException("同步密码错误或数据已损坏", e)
        } catch (e: GeneralSecurityException) {
            throw SyncCryptoException("同步解密失败", e)
        }
    }

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 0xff) }

    private fun aad(iterations: Int, salt: ByteArray): ByteArray {
        val aad = ByteArray(1 + 4 + salt.size)
        aad[0] = VERSION.toByte()
        writeInt(aad, 1, iterations)
        salt.copyInto(aad, 5)
        return aad
    }

    private fun writeInt(out: ByteArray, offset: Int, value: Int) {
        out[offset] = (value ushr 24).toByte()
        out[offset + 1] = (value ushr 16).toByte()
        out[offset + 2] = (value ushr 8).toByte()
        out[offset + 3] = value.toByte()
    }

    private fun readInt(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xff) shl 24) or
            ((bytes[offset + 1].toInt() and 0xff) shl 16) or
            ((bytes[offset + 2].toInt() and 0xff) shl 8) or
            (bytes[offset + 3].toInt() and 0xff)
}

/** 同步密码强度策略（设计 UX：至少 8 位；丢失不可恢复须醒目告知；仅用于本机派生密钥，绝不上传）。 */
sealed class SyncPasswordVerdict {
    data class Rejected(val reason: String) : SyncPasswordVerdict()
    data class Accepted(val strength: Strength) : SyncPasswordVerdict()
    enum class Strength { BASIC, STRONG }
}

object SyncPasswordPolicy {
    const val MIN_LENGTH = 8
    const val STRONG_LENGTH = 12

    fun check(password: CharArray): SyncPasswordVerdict {
        if (password.size < MIN_LENGTH) {
            return SyncPasswordVerdict.Rejected("同步密码至少 8 位（建议使用 4 个以上单词的短语）")
        }
        if (password.all { it == password[0] }) {
            return SyncPasswordVerdict.Rejected("同步密码过于简单，请更换")
        }
        val classes = listOf(
            password.any { it.isLowerCase() },
            password.any { it.isUpperCase() },
            password.any { it.isDigit() },
            password.any { !it.isLetterOrDigit() },
        ).count { it }
        return when {
            password.size >= STRONG_LENGTH && classes >= 2 -> SyncPasswordVerdict.Accepted(SyncPasswordVerdict.Strength.STRONG)
            classes >= 2 || password.size >= STRONG_LENGTH -> SyncPasswordVerdict.Accepted(SyncPasswordVerdict.Strength.BASIC)
            else -> SyncPasswordVerdict.Rejected("同步密码请混合字母与数字，或使用更长的短语")
        }
    }
}
