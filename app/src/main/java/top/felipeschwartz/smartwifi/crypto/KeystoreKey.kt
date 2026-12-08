package top.felipeschwartz.smartwifi.crypto

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * Chave AES-256 guardada no Android Keystore: ela não sai do aparelho e não pode ser exportada,
 * nem por quem consiga ler os arquivos do app. Não exige que o usuário desbloqueie a tela, para
 * o serviço em segundo plano conseguir ler as senhas.
 */
internal object KeystoreKey {
    private const val PROVIDER = "AndroidKeyStore"

    /** Devolve a chave com esse nome, criando-a na primeira vez. */
    @Synchronized
    fun get(alias: String): SecretKey {
        val keyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (keyStore.getKey(alias, null) as? SecretKey)?.let { return it }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }
}
