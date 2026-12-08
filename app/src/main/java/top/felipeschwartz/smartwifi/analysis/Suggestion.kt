package top.felipeschwartz.smartwifi.analysis

import top.felipeschwartz.smartwifi.rules.Rules

/** Parâmetros que uma sugestão pode mudar. */
enum class Param(val label: String) {
    RETURN5("Voltar ao 5 GHz a partir de"),
    MIN24("Só sair do 5 GHz se o 2,4 GHz estiver a partir de"),
}

/** Mudança de um parâmetro, em dBm: de [from] para [to]. */
data class RuleChange(val param: Param, val from: Int, val to: Int)

/**
 * Uma sugestão para o usuário. Com [change] ela propõe mudar um parâmetro ("Aplicar" ou
 * "Ignorar"); sem [change] é só uma informação ("Entendi"). O [id] é estável: serve para lembrar
 * que o usuário ignorou.
 */
data class Suggestion(
    val id: String,
    val title: String,
    val reason: String,
    val change: RuleChange? = null,
)

/** O que foi analisado: as sugestões e quanto tempo de log foi lido. */
data class Analysis(val suggestions: List<Suggestion>, val spanHours: Double)

/** Estado do aparelho que muda o texto de algumas sugestões. */
data class AnalysisContext(
    val rules: Rules,
    val batteryExempt: Boolean,
    val smartWifiOffConfirmed: Boolean,
)

/**
 * Faixas seguras para os parâmetros, venham de uma sugestão do app ou, no futuro, de uma IA.
 * (São as mesmas da tabela do documento de viabilidade.)
 */
object RuleLimits {
    val LEAVE5: IntRange = -90..-60
    val RETURN5: IntRange = -75..-50
    val MIN24: IntRange = -90..-65
    const val MIN_HYSTERESIS = 5

    /** Ajusta o limite de volta às faixas: dentro da faixa e pelo menos 5 dBm acima do de saída. */
    fun clampReturn5(value: Int, leave5: Int): Int =
        value.coerceIn(RETURN5.first, RETURN5.last).coerceAtLeast(leave5 + MIN_HYSTERESIS)

    fun clampMin24(value: Int): Int = value.coerceIn(MIN24.first, MIN24.last)

    /** Devolve a mensagem do problema, ou null se os parâmetros estão dentro das faixas. */
    fun check(r: Rules): String? = when {
        r.leave5Dbm !in LEAVE5 -> "O limite de saída do 5 GHz precisa ficar entre ${LEAVE5.first} e ${LEAVE5.last} dBm."
        r.return5Dbm !in RETURN5 -> "O limite de volta ao 5 GHz precisa ficar entre ${RETURN5.first} e ${RETURN5.last} dBm."
        r.return5Dbm < r.leave5Dbm + MIN_HYSTERESIS ->
            "O limite de volta precisa ficar pelo menos $MIN_HYSTERESIS dBm acima do de saída."
        r.min24ToLeaveDbm !in MIN24 -> "O mínimo do 2,4 GHz precisa ficar entre ${MIN24.first} e ${MIN24.last} dBm."
        else -> null
    }
}

/** Devolve os parâmetros com a mudança aplicada (só o valor novo, [RuleChange.to], é usado). */
fun Rules.withChange(change: RuleChange): Rules = when (change.param) {
    Param.RETURN5 -> copy(return5Dbm = change.to)
    Param.MIN24 -> copy(min24ToLeaveDbm = change.to)
}
