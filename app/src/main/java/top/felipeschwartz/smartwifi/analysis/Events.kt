package top.felipeschwartz.smartwifi.analysis

import java.time.LocalDateTime

/** Banda como número, para facilitar comparações. */
internal const val BAND_24 = 24
internal const val BAND_5 = 5

/** Eventos extraídos do texto do log. */
internal sealed class Ev {
    abstract val time: LocalDateTime
}

/** Decisão de sair do 5 GHz. [best24] só existe nas versões com a conferência do 2,4 GHz. */
internal data class ExitEv(override val time: LocalDateTime, val rssi5: Int, val best24: Int?) : Ev()

/** Decisão de voltar ao 5 GHz, com o sinal do 5 GHz visto na varredura. */
internal data class ReturnEv(override val time: LocalDateTime, val rssi5: Int) : Ev()

/** O 5 GHz estava fraco, mas o app ficou nele por falta de 2,4 GHz disponível. */
internal data class StayEv(override val time: LocalDateTime) : Ev()

/** O celular conectou em uma banda. */
internal data class ConnectEv(
    override val time: LocalDateTime,
    val band: Int,
    val rssi: Int,
    val link: Int,
    val bssid: String? = null,
) : Ev()

internal data class DisconnectEv(override val time: LocalDateTime) : Ev()

/** A internet passou a sair pelos dados móveis. */
internal data class MobileFlipEv(override val time: LocalDateTime) : Ev()

/** O aparelho ficou sem rede padrão. */
internal data class NoDefaultEv(override val time: LocalDateTime) : Ev()

internal data class ProcessEv(override val time: LocalDateTime) : Ev()
internal data class ServiceStartEv(override val time: LocalDateTime) : Ev()

/** O app religou o serviço porque o usuário o abriu (diferente de um reinício feito pelo Android). */
internal data class RelaunchEv(override val time: LocalDateTime) : Ev()

internal object Events {
    private val EXIT = Regex("""^AUTO: 5 GHz a (-?\d+) dBm .*preferir 2,4 GHz""")
    private val EXIT_24 = Regex("""2,4 GHz visto a (-?\d+) dBm""")
    private val RETURN = Regex("""^AUTO: 5 GHz visto a (-?\d+) dBm .*preferir 5 GHz""")
    private val CONNECT = Regex(
        """^REDE: .* em (2,4|5) GHz, (-?\d+) dBm, bssid ((?!00:00:00:00:00:00)[0-9a-f:]{17}), link (-?\d+) Mbps, internet (?:NÃO validada|validada)"""
    )
    // Formato das versões em que a tela (e não o serviço) registrava a conexão.
    private val CONNECT_OLD = Regex(
        """^Conectado a .* em (2,4|5) GHz, (-?\d+) dBm, bssid ([0-9a-f:]{17}), estado COMPLETED, link (-?\d+) Mbps"""
    )

    fun from(lines: List<LogLine>): List<Ev> {
        val out = ArrayList<Ev>(lines.size)
        for ((t, text) in lines) {
            when {
                text.startsWith("AUTO: 5 GHz a ") && "preferir 2,4 GHz" in text -> {
                    val rssi5 = EXIT.find(text)?.groupValues?.get(1)?.toIntOrNull()
                    if (rssi5 != null) {
                        val best24 = EXIT_24.find(text)?.groupValues?.get(1)?.toIntOrNull()
                        out += ExitEv(t, rssi5, best24)
                    }
                }
                text.startsWith("AUTO: 5 GHz visto a ") && "preferir 5 GHz" in text -> {
                    val rssi5 = RETURN.find(text)?.groupValues?.get(1)?.toIntOrNull()
                    if (rssi5 != null) out += ReturnEv(t, rssi5)
                }
                text.startsWith("AUTO:") && "ficando no 5 GHz" in text -> out += StayEv(t)
                text.startsWith("REDE: ") || text.startsWith("Conectado a ") -> {
                    val m = CONNECT.find(text) ?: CONNECT_OLD.find(text)
                    if (m != null) {
                        val band = if (m.groupValues[1] == "5") BAND_5 else BAND_24
                        val rssi = m.groupValues[2].toIntOrNull()
                        val bssid = m.groupValues[3]
                        val link = m.groupValues[4].toIntOrNull()
                        if (rssi != null && link != null) out += ConnectEv(t, band, rssi, link, bssid)
                    } else if (text == "REDE: Wi-Fi desconectado.") {
                        out += DisconnectEv(t)
                    }
                }
                text == "Desconectado do Wi-Fi." -> out += DisconnectEv(t)
                text == "INTERNET: agora sai pelo dados móveis." -> out += MobileFlipEv(t)
                text == "INTERNET: sem rede padrão." -> out += NoDefaultEv(t)
                text.startsWith("PROCESSO:") -> out += ProcessEv(t)
                text == "AUTO: serviço iniciado." -> out += ServiceStartEv(t)
                text == "AUTO: religando o serviço." -> out += RelaunchEv(t)
            }
        }
        return out
    }
}
