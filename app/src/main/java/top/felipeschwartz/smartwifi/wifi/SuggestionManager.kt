package top.felipeschwartz.smartwifi.wifi

import android.content.Context
import android.os.Build
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSuggestion
import top.felipeschwartz.smartwifi.analysis.Msg

/** [message] é o texto em português que vai para o log; [msg] é o texto para a tela (idioma do app). */
data class SuggestionResult(val ok: Boolean, val message: String, val msg: Msg)

/**
 * Envia ao sistema as redes do par como sugestões, com prioridades.
 * Quem decide se e quando trocar é o Android; o app só influencia.
 * Na API de sugestões, quanto MAIOR o número, maior a prioridade (0 é a menor).
 * Confirmado na documentação oficial de WifiNetworkSuggestion.Builder#setPriority.
 */
class SuggestionManager(context: Context) {
    private companion object {
        const val HIGH = 1 // maior número = maior prioridade
        const val LOW = 0
    }

    private val wifi = context.applicationContext
        .getSystemService(Context.WIFI_SERVICE) as WifiManager

    /** Substitui todas as sugestões do app, deixando [prefer] com a prioridade mais alta. */
    fun apply(pair: NetworkPair, prefer: Band): SuggestionResult {
        if (!pair.isComplete) {
            return SuggestionResult(
                false, "Preencha os nomes e as senhas das duas redes (nomes diferentes entre si).", Msg("sres_fill"),
            )
        }
        val suggestions = try {
            listOf(
                build(pair.ssid24, pair.pass24, if (prefer == Band.GHZ_24) HIGH else LOW),
                build(pair.ssid5, pair.pass5, if (prefer == Band.GHZ_5) HIGH else LOW),
            )
        } catch (e: IllegalArgumentException) {
            return SuggestionResult(
                false,
                "Dados inválidos (senha WPA2 deve ter de 8 a 63 caracteres): ${e.message}",
                Msg("sres_invalid", e.message ?: ""),
            )
        }

        // Para mudar a prioridade, remove tudo do app e envia de novo.
        // Lista vazia remove todas as sugestões deste app.
        wifi.removeNetworkSuggestions(emptyList())
        val status = wifi.addNetworkSuggestions(suggestions)
        return SuggestionResult(
            ok = status == WifiManager.STATUS_NETWORK_SUGGESTIONS_SUCCESS,
            message = describe(status),
            msg = describeMsg(status),
        )
    }

    fun removeAll(): SuggestionResult {
        val status = wifi.removeNetworkSuggestions(emptyList())
        return SuggestionResult(
            ok = status == WifiManager.STATUS_NETWORK_SUGGESTIONS_SUCCESS,
            message = describe(status),
            msg = describeMsg(status),
        )
    }

    /** Descreve as sugestões que o sistema guarda em nome do app (precisa de Android 13+). */
    fun listCurrent(): List<String> {
        if (Build.VERSION.SDK_INT < 33) return listOf("Listagem exige Android 13 ou mais novo.")
        return try {
            val list = wifi.networkSuggestions
            if (list.isEmpty()) listOf("O sistema não guarda nenhuma sugestão deste app.")
            else list.map {
                "Sistema guarda: ${it.ssid} prioridade=${it.priority} (maior = preferida) autojoin=${it.isInitialAutojoinEnabled}"
            }
        } catch (e: Exception) {
            listOf("Não foi possível listar: ${e.message}")
        }
    }

    private fun build(ssid: String, pass: String, priority: Int): WifiNetworkSuggestion {
        val builder = WifiNetworkSuggestion.Builder()
            .setSsid(ssid)
            .setPriority(priority)
            .setIsInitialAutojoinEnabled(true)
            // Sem isto o sistema não avisa o app quando conecta por uma sugestão (EVENTO no log).
            .setIsAppInteractionRequired(true)
        if (pass.isNotEmpty()) builder.setWpa2Passphrase(pass)
        return builder.build()
    }

    private fun describeMsg(status: Int): Msg = when (status) {
        WifiManager.STATUS_NETWORK_SUGGESTIONS_SUCCESS -> Msg("sres_success")
        WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_APP_DISALLOWED -> Msg("sres_disallowed")
        WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_ADD_DUPLICATE -> Msg("sres_duplicate")
        WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_ADD_EXCEEDS_MAX_PER_APP -> Msg("sres_exceeds")
        WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_ADD_NOT_ALLOWED -> Msg("sres_not_allowed")
        WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_ADD_INVALID -> Msg("sres_add_invalid")
        WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_REMOVE_INVALID -> Msg("sres_remove_invalid")
        WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_INTERNAL -> Msg("sres_internal")
        else -> Msg("sres_unknown", status)
    }

    private fun describe(status: Int): String = when (status) {
        WifiManager.STATUS_NETWORK_SUGGESTIONS_SUCCESS -> "Sugestões enviadas ao sistema."
        WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_APP_DISALLOWED ->
            "O usuário não autorizou o app a sugerir redes (ou revogou)."
        WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_ADD_DUPLICATE ->
            "Sugestão duplicada (já existe uma igual)."
        WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_ADD_EXCEEDS_MAX_PER_APP ->
            "Excedeu o limite de sugestões por app."
        WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_ADD_NOT_ALLOWED ->
            "O sistema não permite adicionar sugestões agora."
        WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_ADD_INVALID ->
            "Sugestão inválida segundo o sistema."
        WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_REMOVE_INVALID ->
            "Remoção inválida."
        WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_INTERNAL ->
            "Erro interno do Wi-Fi do sistema."
        else -> "Código de retorno desconhecido: $status"
    }
}
