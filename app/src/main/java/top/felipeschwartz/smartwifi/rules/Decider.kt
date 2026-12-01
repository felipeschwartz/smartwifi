package top.felipeschwartz.smartwifi.rules

import top.felipeschwartz.smartwifi.wifi.Band

/** Parâmetros da regra. Os limiares são em dBm do 5 GHz (mais negativo = mais fraco). */
data class Rules(
    /** Sai do 5 GHz quando o sinal dele fica ABAIXO disto. */
    val leave5Dbm: Int = -75,
    /** Volta ao 5 GHz quando o sinal dele (visto na varredura) fica IGUAL OU ACIMA disto. */
    val return5Dbm: Int = -65,
    /** Quanto tempo o 5 GHz precisa ficar fraco antes de sair. */
    val holdLeaveMs: Long = 10_000,
    /** Quanto tempo o 5 GHz precisa ficar bom antes de voltar. */
    val holdReturnMs: Long = 15_000,
    /** Tempo mínimo entre duas trocas, para não alternar de banda toda hora. */
    val cooldownMs: Long = 60_000,
)

enum class Decision { NONE, GO_24, GO_5 }

data class Outcome(val decision: Decision, val reason: String = "")

/**
 * Uma leitura do ambiente.
 *
 * @property band banda da conexão atual SE ela pertence ao par e está estável (COMPLETED);
 *   null em qualquer outro caso (desconectado, a meio de uma troca, rede de fora do par).
 * @property connectedRssi sinal da conexão atual.
 * @property best5Dbm melhor sinal recente do 5 GHz do par visto em varredura, ou null.
 */
data class Sample(
    val timeMs: Long,
    val band: Band?,
    val connectedRssi: Int?,
    val best5Dbm: Int?,
)

/**
 * Decide quando trocar de banda. Código puro, sem Android, para ser testado no computador.
 * A histerese vem de dois limiares diferentes (sair abaixo de -75, voltar a partir de -65)
 * mais um tempo de espera e um intervalo mínimo entre trocas.
 */
class Decider {
    private var weakSinceMs: Long? = null
    private var goodSinceMs: Long? = null
    private var lastSwitchMs: Long = Long.MIN_VALUE / 2

    fun evaluate(s: Sample, r: Rules): Outcome {
        val band = s.band
        if (band == null || s.timeMs - lastSwitchMs < r.cooldownMs) {
            resetTimers()
            return NONE
        }
        when (band) {
            Band.GHZ_5 -> {
                goodSinceMs = null
                val rssi = s.connectedRssi
                if (rssi != null && rssi < r.leave5Dbm) {
                    val since = weakSinceMs ?: s.timeMs.also { weakSinceMs = it }
                    if (s.timeMs - since >= r.holdLeaveMs) {
                        weakSinceMs = null
                        return Outcome(
                            Decision.GO_24,
                            "5 GHz a $rssi dBm (limite ${r.leave5Dbm}) há ${(s.timeMs - since) / 1000} s: preferir 2,4 GHz"
                        )
                    }
                } else {
                    weakSinceMs = null
                }
            }
            Band.GHZ_24 -> {
                weakSinceMs = null
                val best5 = s.best5Dbm
                if (best5 != null && best5 >= r.return5Dbm) {
                    val since = goodSinceMs ?: s.timeMs.also { goodSinceMs = it }
                    if (s.timeMs - since >= r.holdReturnMs) {
                        goodSinceMs = null
                        return Outcome(
                            Decision.GO_5,
                            "5 GHz visto a $best5 dBm (mínimo ${r.return5Dbm}) há ${(s.timeMs - since) / 1000} s: preferir 5 GHz"
                        )
                    }
                } else {
                    goodSinceMs = null
                }
            }
            else -> resetTimers()
        }
        return NONE
    }

    /** Avisa que uma troca foi pedida, para iniciar o intervalo mínimo. */
    fun onSwitched(timeMs: Long) {
        lastSwitchMs = timeMs
        resetTimers()
    }

    /** Zera as esperas (por exemplo, quando a tela apagou e ligou de novo). */
    fun reset() = resetTimers()

    private fun resetTimers() {
        weakSinceMs = null
        goodSinceMs = null
    }

    private companion object {
        val NONE = Outcome(Decision.NONE)
    }
}
