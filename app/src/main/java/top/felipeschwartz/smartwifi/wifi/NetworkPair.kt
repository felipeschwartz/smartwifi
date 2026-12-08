package top.felipeschwartz.smartwifi.wifi

import android.content.Context
import top.felipeschwartz.smartwifi.AppLog
import top.felipeschwartz.smartwifi.crypto.KeystoreKey
import top.felipeschwartz.smartwifi.crypto.SecretBox
import top.felipeschwartz.smartwifi.rules.Rules

/**
 * Par de redes da mesma casa: uma em 2,4 GHz e outra em 5 GHz, com nomes diferentes
 * (ex.: "schwartz" e "schwartz5G").
 */
data class NetworkPair(
    val ssid24: String = "",
    val pass24: String = "",
    val ssid5: String = "",
    val pass5: String = "",
) {
    val isComplete: Boolean
        get() = ssid24.isNotBlank() && ssid5.isNotBlank() && ssid24 != ssid5 &&
            pass24.isNotBlank() && pass5.isNotBlank()

    fun bandOf(ssid: String?): Band? = when (ssid) {
        null -> null
        ssid24 -> Band.GHZ_24
        ssid5 -> Band.GHZ_5
        else -> null
    }
}

/**
 * Guarda o par de redes em SharedPreferences. Os nomes ficam em texto; as **senhas ficam
 * criptografadas** (AES-256-GCM) com uma chave do Android Keystore, que não sai do aparelho.
 * O arquivo é excluído do backup (veja `backup_rules.xml` e `data_extraction_rules.xml`).
 *
 * Versões antigas guardavam as senhas em texto puro: na primeira leitura elas são migradas
 * para o formato criptografado e o texto puro é apagado.
 */
class PairStore(context: Context) {
    companion object {
        private const val KEY_ALIAS = "smartwifi_pair_key"
        private const val ENC_24 = "pass24_enc"
        private const val ENC_5 = "pass5_enc"
        private const val PURPOSE_24 = "pass24"
        private const val PURPOSE_5 = "pass5"

        /** Segundos com o 5 GHz fraco antes de sair (ajustável na tela). */
        const val DEFAULT_HOLD_LEAVE_S = 6

        /** Segundos com o 5 GHz bom antes de voltar (ajustável na tela). */
        const val DEFAULT_HOLD_RETURN_S = 6
    }

    private val prefs = context.applicationContext
        .getSharedPreferences("smartwifi_pair", Context.MODE_PRIVATE)

    private val box = SecretBox { KeystoreKey.get(KEY_ALIAS) }

    // Evita decifrar a cada leitura (a tela e o serviço leem a cada 2 s): só decifra de novo
    // quando o que está gravado muda.
    private var cacheKey: String? = null
    private var cachePair: NetworkPair? = null

    fun load(): NetworkPair {
        migrateLegacyPasswords()
        val ssid24 = prefs.getString("ssid24", "") ?: ""
        val ssid5 = prefs.getString("ssid5", "") ?: ""
        val enc24 = prefs.getString(ENC_24, null)
        val enc5 = prefs.getString(ENC_5, null)
        val key = "$ssid24|$enc24|$ssid5|$enc5|${prefs.getString("pass24", null)}|${prefs.getString("pass5", null)}"
        val cached = cachePair
        if (cached != null && cacheKey == key) return cached
        val pair = NetworkPair(
            ssid24 = ssid24,
            pass24 = readPassword(enc24, "pass24", PURPOSE_24),
            ssid5 = ssid5,
            pass5 = readPassword(enc5, "pass5", PURPOSE_5),
        )
        cacheKey = key
        cachePair = pair
        return pair
    }

    /**
     * Devolve a senha decifrada. Se ela ainda estiver no formato antigo (texto puro, caso a
     * migração tenha falhado), usa esse valor. Se não der para decifrar (por exemplo, a chave
     * do Keystore se perdeu), devolve vazio: a rede passa a contar como "não configurada" e o
     * usuário digita a senha de novo.
     */
    private fun readPassword(encrypted: String?, legacyKey: String, purpose: String): String {
        if (!encrypted.isNullOrEmpty()) return box.decrypt(encrypted, purpose) ?: ""
        return prefs.getString(legacyKey, "") ?: ""
    }

    /** Converte senhas gravadas em texto puro por versões antigas para o formato criptografado. */
    private fun migrateLegacyPasswords() {
        val legacy24 = prefs.getString("pass24", null)
        val legacy5 = prefs.getString("pass5", null)
        if (legacy24 == null && legacy5 == null) return
        try {
            val editor = prefs.edit()
            if (legacy24 != null) {
                if (legacy24.isNotEmpty()) editor.putString(ENC_24, box.encrypt(legacy24, PURPOSE_24))
                editor.remove("pass24")
            }
            if (legacy5 != null) {
                if (legacy5.isNotEmpty()) editor.putString(ENC_5, box.encrypt(legacy5, PURPOSE_5))
                editor.remove("pass5")
            }
            editor.apply()
            AppLog.add("SENHAS: as senhas das redes foram protegidas com criptografia.")
        } catch (e: Exception) {
            // Mantém o texto antigo (ainda funciona) e tenta de novo na próxima leitura.
            AppLog.add("SENHAS: não consegui migrar para o armazenamento criptografado: ${e.message}")
        }
    }

    /** Limiares da regra (os demais parâmetros ficam nos valores padrão). */
    fun loadRules(): Rules = Rules(
        leave5Dbm = prefs.getInt("leave5", -75),
        return5Dbm = prefs.getInt("return5", -65),
        holdLeaveMs = prefs.getInt("holdLeaveS", DEFAULT_HOLD_LEAVE_S) * 1000L,
        holdReturnMs = prefs.getInt("holdReturnS", DEFAULT_HOLD_RETURN_S) * 1000L,
        min24ToLeaveDbm = prefs.getInt("min24", -80),
    )

    fun saveRules(leave5Dbm: Int, return5Dbm: Int, holdLeaveS: Int, holdReturnS: Int, min24ToLeaveDbm: Int) {
        prefs.edit()
            .putInt("leave5", leave5Dbm)
            .putInt("return5", return5Dbm)
            .putInt("holdLeaveS", holdLeaveS)
            .putInt("holdReturnS", holdReturnS)
            .putInt("min24", min24ToLeaveDbm)
            .apply()
    }

    /** Se o usuário deixou a automação ligada (para religar o serviço quando o app abrir). */
    var autoEnabled: Boolean
        get() = prefs.getBoolean("auto", false)
        set(value) {
            prefs.edit().putBoolean("auto", value).apply()
        }

    /** Texto da última troca de banda feita pelo app (mostrado na tela inicial). */
    var lastSwitch: String
        get() = prefs.getString("lastSwitch", "") ?: ""
        set(value) {
            prefs.edit().putString("lastSwitch", value).apply()
        }

    /** O usuário marcou que esqueceu, no Android, as redes salvas com o mesmo nome das suas. */
    var savedNetworksForgotten: Boolean
        get() = prefs.getBoolean("savedForgotten", false)
        set(value) {
            prefs.edit().putBoolean("savedForgotten", value).apply()
        }

    /** O serviço pediu uma troca e o Android não usou a sugestão do app (provável rede salva). */
    var savedNetworkSuspected: Boolean
        get() = prefs.getBoolean("savedSuspected", false)
        set(value) {
            prefs.edit().putBoolean("savedSuspected", value).apply()
        }

    /** A configuração inicial foi concluída (o app abre direto no painel). */
    var setupDone: Boolean
        get() = prefs.getBoolean("setupDone", false)
        set(value) {
            prefs.edit().putBoolean("setupDone", value).apply()
        }

    /** O usuário marcou que desativou o "Wi-Fi inteligente" da Samsung. */
    var smartWifiOffConfirmed: Boolean
        get() = prefs.getBoolean("smartOff", false)
        set(value) {
            prefs.edit().putBoolean("smartOff", value).apply()
        }

    /** O serviço marcou "estou vivo" ao iniciar; só o próprio app apaga a marca ao parar (ver ServiceKill). */
    var serviceAlive: Boolean
        get() = prefs.getBoolean("serviceAlive", false)
        set(value) {
            prefs.edit().putBoolean("serviceAlive", value).apply()
        }

    /** Hora do boot (ms) vista na última partida do serviço. */
    var serviceBootMs: Long
        get() = prefs.getLong("serviceBootMs", 0L)
        set(value) {
            prefs.edit().putLong("serviceBootMs", value).apply()
        }

    /** Quantas vezes o Android encerrou o serviço, e quando foi a última (ms desde 1970; 0 = nunca). */
    var killCount: Int
        get() = prefs.getInt("killCount", 0)
        set(value) {
            prefs.edit().putInt("killCount", value).apply()
        }

    var lastKillMs: Long
        get() = prefs.getLong("lastKillMs", 0L)
        set(value) {
            prefs.edit().putLong("lastKillMs", value).apply()
        }

    /** Valor de [lastKillMs] que o usuário já viu e dispensou no aviso do painel. */
    var killNoticeDismissedMs: Long
        get() = prefs.getLong("killDismissedMs", 0L)
        set(value) {
            prefs.edit().putLong("killDismissedMs", value).apply()
        }

    /** Ids das sugestões do analisador que o usuário dispensou. */
    var ignoredSuggestions: Set<String>
        get() = prefs.getStringSet("ignoredSuggestions", emptySet())?.toSet() ?: emptySet()
        set(value) {
            prefs.edit().putStringSet("ignoredSuggestions", value).apply()
        }

    /** Última sugestão aplicada, no formato "PARAM|de|para" (para o botão Desfazer). Vazio se não há. */
    var lastApplied: String
        get() = prefs.getString("lastApplied", "") ?: ""
        set(value) {
            prefs.edit().putString("lastApplied", value).apply()
        }

    /** Muda um só parâmetro da regra, mantendo os demais. */
    fun updateRules(r: Rules) = saveRules(
        r.leave5Dbm, r.return5Dbm, (r.holdLeaveMs / 1000).toInt(), (r.holdReturnMs / 1000).toInt(), r.min24ToLeaveDbm,
    )

    /** Grava o par de redes. Devolve false se não conseguiu criptografar as senhas (nada é gravado em texto puro). */
    fun save(pair: NetworkPair): Boolean {
        val enc24: String
        val enc5: String
        try {
            enc24 = if (pair.pass24.isEmpty()) "" else box.encrypt(pair.pass24, PURPOSE_24)
            enc5 = if (pair.pass5.isEmpty()) "" else box.encrypt(pair.pass5, PURPOSE_5)
        } catch (e: Exception) {
            AppLog.add("SENHAS: não consegui criptografar as senhas, nada foi gravado: ${e.message}")
            return false
        }
        prefs.edit()
            .putString("ssid24", pair.ssid24)
            .putString("ssid5", pair.ssid5)
            .putString(ENC_24, enc24)
            .putString(ENC_5, enc5)
            .remove("pass24") // apaga qualquer senha em texto puro de versões antigas
            .remove("pass5")
            .apply()
        cacheKey = null
        return true
    }
}
