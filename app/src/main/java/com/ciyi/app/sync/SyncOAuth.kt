package com.ciyi.app.sync

import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Base64

data class PkcePair(val verifier: String, val challengeS256: String)

data class OAuthFlowState(val pkce: PkcePair, val state: String)

/**
 * OAuth2 + PKCE（S256）纯逻辑骨架（阿里云盘无后端客户端授权流程适用；不发起任何网络请求）。
 * 流程：本机生成 code_verifier（43–128 字符 base64url）与 state → 浏览器/系统 Custom Tab 打开授权页
 * → 回调携带 code+state（state 必须与本地一致）→ 用 code + code_verifier 调 token 端点换取 access/refresh token。
 */
object SyncOAuth {
    const val VERIFIER_BYTES = 32
    const val STATE_BYTES = 16
    private const val MIN_VERIFIER_LEN = 43
    private const val MAX_VERIFIER_LEN = 128

    fun pkceS256(verifier: String): String =
        base64UrlNoPadding(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))

    fun generatePkce(): PkcePair {
        val verifier = base64UrlNoPadding(SyncCrypto.randomBytes(VERIFIER_BYTES))
        return PkcePair(verifier, pkceS256(verifier))
    }

    fun generateState(): String = base64UrlNoPadding(SyncCrypto.randomBytes(STATE_BYTES))

    fun generateFlow(): OAuthFlowState = OAuthFlowState(generatePkce(), generateState())

    fun isValidVerifier(verifier: String): Boolean =
        verifier.length in MIN_VERIFIER_LEN..MAX_VERIFIER_LEN &&
            verifier.all { it.isLetterOrDigit() || it in "-._~" }

    fun buildAuthorizationUrl(
        authorizeEndpoint: String,
        clientId: String,
        redirectUri: String,
        scope: String,
        flow: OAuthFlowState,
        extraParams: Map<String, String> = emptyMap(),
    ): String {
        require(authorizeEndpoint.startsWith("https://")) { "授权端点必须为 https" }
        require(clientId.isNotBlank()) { "clientId 不能为空" }
        require(redirectUri.isNotBlank()) { "redirectUri 不能为空" }
        require(isValidVerifier(flow.pkce.verifier)) { "code_verifier 不合法" }
        require(flow.pkce.challengeS256 == pkceS256(flow.pkce.verifier)) { "code_challenge 必须为 verifier 的 S256" }
        val params = linkedMapOf(
            "response_type" to "code",
            "client_id" to clientId,
            "redirect_uri" to redirectUri,
            "scope" to scope,
            "state" to flow.state,
            "code_challenge" to flow.pkce.challengeS256,
            "code_challenge_method" to "S256",
        )
        extraParams.forEach { (k, v) -> if (!params.containsKey(k)) params[k] = v }
        val sep = if ('?' in authorizeEndpoint) "&" else "?"
        return authorizeEndpoint + sep + params.entries.joinToString("&") { (k, v) -> "${encode(k)}=${encode(v)}" }
    }

    fun validateCallbackState(callbackState: String?, expectedState: String): Boolean =
        !callbackState.isNullOrEmpty() && callbackState == expectedState

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun base64UrlNoPadding(bytes: ByteArray): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
}
