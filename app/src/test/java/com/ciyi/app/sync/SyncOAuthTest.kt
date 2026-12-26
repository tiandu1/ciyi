package com.ciyi.app.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** 云同步骨架：OAuth2+PKCE（S256）纯逻辑（RFC 7636 向量/URL 构造/state 校验；无网络）。 */
class SyncOAuthTest {

    @Test fun pkceS256MatchesRfc7636TestVector() {
        // RFC 7636 Appendix B
        val verifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", SyncOAuth.pkceS256(verifier))
        assertTrue(SyncOAuth.isValidVerifier(verifier))
    }

    @Test fun generatedFlowHasValidVerifierStateAndChallenge() {
        val flow = SyncOAuth.generateFlow()
        assertTrue(SyncOAuth.isValidVerifier(flow.pkce.verifier))
        assertEquals(SyncOAuth.pkceS256(flow.pkce.verifier), flow.pkce.challengeS256)
        assertTrue(flow.state.length >= 16)
        assertFalse(flow.pkce.verifier.all { it.isLetterOrDigit() } && flow.state.isEmpty())
        val other = SyncOAuth.generateFlow()
        assertNotEquals(flow.pkce.verifier, other.pkce.verifier)
        assertNotEquals(flow.state, other.state)
        assertFalse(SyncOAuth.isValidVerifier("too-short"))
        assertFalse(SyncOAuth.isValidVerifier("a".repeat(43) + " "))
    }

    @Test fun authorizationUrlCarriesPkceAndStateWithoutSecret() {
        val flow = SyncOAuth.generateFlow()
        val url = SyncOAuth.buildAuthorizationUrl(
            authorizeEndpoint = "https://openapi.alipan.com/oauth/authorize",
            clientId = "ciyi-android",
            redirectUri = "ciyi://oauth/alipan",
            scope = "user:base file:all:read file:all:write",
            flow = flow,
        )
        assertTrue(url.startsWith("https://openapi.alipan.com/oauth/authorize?"))
        assertTrue(url.contains("response_type=code"))
        assertTrue(url.contains("client_id=ciyi-android"))
        assertTrue(url.contains("redirect_uri=ciyi%3A%2F%2Foauth%2Falipan"))
        assertTrue(url.contains("scope=user%3Abase%20file%3Aall%3Aread%20file%3Aall%3Awrite"))
        assertTrue(url.contains("state=${flow.state}"))
        assertTrue(url.contains("code_challenge=${flow.pkce.challengeS256}"))
        assertTrue(url.contains("code_challenge_method=S256"))
        assertFalse("授权 URL 不得携带 code_verifier", url.contains("code_verifier="))
        assertFalse("授权 URL 不得携带任何 secret", url.contains("secret"))
    }

    @Test fun authorizationUrlRejectsInsecureOrInconsistentInput() {
        val flow = SyncOAuth.generateFlow()
        assertThrows(IllegalArgumentException::class.java) {
            SyncOAuth.buildAuthorizationUrl("http://openapi.alipan.com/oauth/authorize", "c", "ciyi://cb", "s", flow)
        }
        assertThrows(IllegalArgumentException::class.java) {
            SyncOAuth.buildAuthorizationUrl("https://openapi.alipan.com/oauth/authorize", "", "ciyi://cb", "s", flow)
        }
        val tampered = flow.copy(pkce = flow.pkce.copy(challengeS256 = "A".repeat(43)))
        assertThrows(IllegalArgumentException::class.java) {
            SyncOAuth.buildAuthorizationUrl("https://openapi.alipan.com/oauth/authorize", "c", "ciyi://cb", "s", tampered)
        }
    }

    @Test fun callbackStateValidation() {
        val state = SyncOAuth.generateState()
        assertTrue(SyncOAuth.validateCallbackState(state, state))
        assertFalse(SyncOAuth.validateCallbackState(null, state))
        assertFalse(SyncOAuth.validateCallbackState("", state))
        assertFalse(SyncOAuth.validateCallbackState(state + "x", state))
    }
}
