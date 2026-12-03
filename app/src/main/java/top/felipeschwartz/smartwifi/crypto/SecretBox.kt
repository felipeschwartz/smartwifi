package top.felipeschwartz.smartwifi.crypto

import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Criptografa textos curtos (as senhas das redes) com AES-256-GCM.
 *
 * O resultado é um texto no formato `v1:<base64(iv + dados cifrados)>`. Cada cifragem usa um
 * IV aleatório novo, então o mesmo texto cifrado duas vezes dá resultados diferentes. O campo
 * [purpose] é autenticado junto (AAD): um texto cifrado para um campo não é aceito em outro.
 *
 * Código sem dependência do Android, para ser testado no computador. No aparelho, a chave vem
 * do Android Keystore ([KeystoreKey]).
 */
class SecretBox(private val key: () -> SecretKey) {

    fun encrypt(plain: String, purpose: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        cipher.updateAAD(purpose.toByteArray(Charsets.UTF_8))
        val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val iv = cipher.iv
        check(iv.size == IV_BYTES) { "IV inesperado: ${iv.size} bytes" }
        return PREFIX + Base64.getEncoder().encodeToString(iv + encrypted)
    }

    /** Devolve o texto original, ou null se o dado foi adulterado, é de outro campo ou a chave não serve. */
    fun decrypt(token: String, purpose: String): String? {
        if (!token.startsWith(PREFIX)) return null
        return try {
            val raw = Base64.getDecoder().decode(token.removePrefix(PREFIX))
            if (raw.size <= IV_BYTES) return null
            val iv = raw.copyOfRange(0, IV_BYTES)
            val data = raw.copyOfRange(IV_BYTES, raw.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, iv))
            cipher.updateAAD(purpose.toByteArray(Charsets.UTF_8))
            String(cipher.doFinal(data), Charsets.UTF_8)
        } catch (e: Exception) {
            null
        }
    }

    private companion object {
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val PREFIX = "v1:"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}
