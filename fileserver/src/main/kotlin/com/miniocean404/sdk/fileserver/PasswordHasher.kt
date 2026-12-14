package com.miniocean404.sdk.fileserver

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * 密码摘要结果。宿主按原值保存盐与摘要，供后续校验。
 */
public data class PasswordDigest(
    val saltBase64: String,
    val hashBase64: String,
)

/**
 * 使用 PBKDF2 生成密码摘要。
 *
 * @param password 用户输入的新密码
 * @param salt 随机盐，长度至少 16 字节
 * @param iterations 迭代次数
 * @returns 可持久化的盐与摘要
 */
public fun hashPassword(
    password: String,
    salt: ByteArray,
    iterations: Int = PASSWORD_ITERATIONS,
): PasswordDigest {
    require(password.isNotEmpty()) { "密码不能为空" }
    require(salt.size >= 16) { "密码盐长度不足" }
    val spec = PBEKeySpec(password.toCharArray(), salt, iterations, PASSWORD_KEY_BITS)
    val encoded =
        SecretKeyFactory
            .getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(spec)
            .encoded
    return PasswordDigest(
        saltBase64 = Base64.getEncoder().encodeToString(salt),
        hashBase64 = Base64.getEncoder().encodeToString(encoded),
    )
}

/**
 * 生成随机盐。
 */
public fun newPasswordSalt(): ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }

/**
 * 校验密码。使用常量时间比较，拒绝格式损坏的摘要。
 *
 * @param password 浏览器提交的密码
 * @param digest 已保存的摘要；为 null 表示未启用密码
 * @param iterations 摘要生成时的迭代次数
 */
public fun verifyPassword(
    password: String,
    digest: PasswordDigest?,
    iterations: Int = PASSWORD_ITERATIONS,
): Boolean {
    if (digest == null) return true
    if (password.isEmpty()) return false
    return runCatching {
        val salt = Base64.getDecoder().decode(digest.saltBase64)
        val expected = Base64.getDecoder().decode(digest.hashBase64)
        val actual = hashPassword(password, salt, iterations)
        MessageDigest.isEqual(expected, Base64.getDecoder().decode(actual.hashBase64))
    }.getOrDefault(false)
}

public const val PASSWORD_ITERATIONS: Int = 120_000
private const val PASSWORD_KEY_BITS = 256
