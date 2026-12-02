package top.felipeschwartz.smartwifi.wifi

import android.content.Context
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
        get() = ssid24.isNotBlank() && ssid5.isNotBlank() && ssid24 != ssid5

    fun bandOf(ssid: String?): Band? = when (ssid) {
        null -> null
        ssid24 -> Band.GHZ_24
        ssid5 -> Band.GHZ_5
        else -> null
    }
}

/**
 * Guarda o par de redes em SharedPreferences. As senhas ficam em texto puro: aceitável só
 * para o protótipo. Antes de qualquer versão pública, trocar por armazenamento criptografado.
 */
class PairStore(context: Context) {
    companion object {
        /** Segundos com o 5 GHz fraco antes de sair (ajustável na tela). */
        const val DEFAULT_HOLD_LEAVE_S = 6

        /** Segundos com o 5 GHz bom antes de voltar (ajustável na tela). */
        const val DEFAULT_HOLD_RETURN_S = 6
    }

    private val prefs = context.applicationContext
        .getSharedPreferences("smartwifi_pair", Context.MODE_PRIVATE)

    fun load(): NetworkPair = NetworkPair(
        ssid24 = prefs.getString("ssid24", "") ?: "",
        pass24 = prefs.getString("pass24", "") ?: "",
        ssid5 = prefs.getString("ssid5", "") ?: "",
        pass5 = prefs.getString("pass5", "") ?: "",
    )

    /** Limiares da regra (os demais parâmetros ficam nos valores padrão). */
    fun loadRules(): Rules = Rules(
        leave5Dbm = prefs.getInt("leave5", -75),
        return5Dbm = prefs.getInt("return5", -65),
        holdLeaveMs = prefs.getInt("holdLeaveS", DEFAULT_HOLD_LEAVE_S) * 1000L,
        holdReturnMs = prefs.getInt("holdReturnS", DEFAULT_HOLD_RETURN_S) * 1000L,
    )

    fun saveRules(leave5Dbm: Int, return5Dbm: Int, holdLeaveS: Int, holdReturnS: Int) {
        prefs.edit()
            .putInt("leave5", leave5Dbm)
            .putInt("return5", return5Dbm)
            .putInt("holdLeaveS", holdLeaveS)
            .putInt("holdReturnS", holdReturnS)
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

    fun save(pair: NetworkPair) {
        prefs.edit()
            .putString("ssid24", pair.ssid24)
            .putString("pass24", pair.pass24)
            .putString("ssid5", pair.ssid5)
            .putString("pass5", pair.pass5)
            .apply()
    }
}
