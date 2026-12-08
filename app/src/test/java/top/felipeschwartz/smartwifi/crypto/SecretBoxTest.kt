package top.felipeschwartz.smartwifi.crypto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

class SecretBoxTest {
    private fun newKey(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    private val key = newKey()
    private val box = SecretBox { key }

    @Test
    fun roundTripReturnsTheOriginalText() {
        val token = box.encrypt("minha-senha-123", "pass24")
        assertEquals("minha-senha-123", box.decrypt(token, "pass24"))
    }

    @Test
    fun roundTripWorksWithUnicodeAndLongText() {
        val text = "sênha-ção-ñ-日本語-" + "x".repeat(63)
        assertEquals(text, box.decrypt(box.encrypt(text, "pass5"), "pass5"))
    }

    @Test
    fun tokenDoesNotContainThePlainText() {
        val token = box.encrypt("segredo-bem-visivel", "pass24")
        assertTrue(token.startsWith("v1:"))
        assertTrue("segredo" !in token)
    }

    @Test
    fun sameTextEncryptedTwiceGivesDifferentTokens() {
        val a = box.encrypt("mesma-senha", "pass24")
        val b = box.encrypt("mesma-senha", "pass24")
        assertNotEquals(a, b)
        assertEquals("mesma-senha", box.decrypt(a, "pass24"))
        assertEquals("mesma-senha", box.decrypt(b, "pass24"))
    }

    @Test
    fun tokenForOneFieldIsRejectedForAnother() {
        val token = box.encrypt("senha-2,4", "pass24")
        assertNull(box.decrypt(token, "pass5"))
    }

    @Test
    fun differentKeyCannotDecrypt() {
        val token = box.encrypt("senha", "pass24")
        val other = SecretBox { newKey() }
        assertNull(other.decrypt(token, "pass24"))
    }

    @Test
    fun tamperedTokenIsRejected() {
        val token = box.encrypt("senha-original", "pass24")
        val raw = Base64.getDecoder().decode(token.removePrefix("v1:"))
        raw[raw.size - 1] = (raw[raw.size - 1].toInt() xor 1).toByte() // vira um bit no fim
        val tampered = "v1:" + Base64.getEncoder().encodeToString(raw)
        assertNull(box.decrypt(tampered, "pass24"))
    }

    @Test
    fun garbageInputReturnsNullInsteadOfCrashing() {
        assertNull(box.decrypt("", "pass24"))
        assertNull(box.decrypt("texto qualquer", "pass24"))
        assertNull(box.decrypt("v1:", "pass24"))
        assertNull(box.decrypt("v1:!!!nao-e-base64!!!", "pass24"))
        assertNull(box.decrypt("v1:" + Base64.getEncoder().encodeToString(ByteArray(5)), "pass24"))
    }

    @Test
    fun emptyTextRoundTrips() {
        assertEquals("", box.decrypt(box.encrypt("", "pass24"), "pass24"))
    }
}
