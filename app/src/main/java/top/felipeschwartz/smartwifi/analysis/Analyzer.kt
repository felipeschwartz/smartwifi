package top.felipeschwartz.smartwifi.analysis

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Analisa o log do app e sugere melhorias. É estatística simples sobre o que o próprio app
 * registrou, e não inteligência artificial; cada regra só dispara com um número mínimo de
 * ocorrências, para não concluir nada de poucas amostras. Código puro, testado no computador.
 */
object Analyzer {
    /** Voltas ao 5 GHz: mínimo de voltas que deram certo e de falhas para sugerir o limite de volta. */
    private const val MIN_RETURN_SUCCESSES = 3
    private const val MIN_RETURN_FAILURES = 1

    /** Espera, em segundos, para considerar que uma troca "conectou" (voltas) ou "demorou" (saídas). */
    private const val CONNECT_WINDOW_S = 30L
    private const val LONG_WITHOUT_WIFI_S = 300L

    /** Quedas em até 3 horas, na mesma banda, para chamar de rajada. */
    private const val BURST_MIN_DROPS = 6

    /** Queda com o último sinal abaixo disso: o celular saiu do alcance (ex.: saiu de casa); não é falha da rede. */
    private const val OUT_OF_RANGE_DBM = -80
    private const val BURST_WINDOW_MIN = 180L

    /** Padrões nas quedas (ponto da mesh e horário): mínimos para não concluir de poucas amostras. */
    private const val PATTERN_MIN_DROPS = 8
    private const val PATTERN_MIN_NODE_DROPS = 6
    private const val NODE_MIN_SHARE = 70 // % das quedas no mesmo ponto
    private const val NODE_MIN_EXCESS = 25 // pontos percentuais acima da fatia das conexões
    private const val PATTERN_WINDOW_H = 3
    private const val HOUR_MIN_SHARE = 60 // % das quedas na mesma janela do dia
    private const val PATTERN_MIN_DAYS = 3

    private const val MIN_MOBILE_FLIPS = 5
    private const val MIN_SYSTEM_RESTARTS = 2

    private val HOUR_MIN = DateTimeFormatter.ofPattern("HH:mm")
    private val DAY_MONTH = DateTimeFormatter.ofPattern("dd/MM")

    fun analyze(lines: List<LogLine>, ctx: AnalysisContext): Analysis {
        if (lines.isEmpty()) return Analysis(emptyList(), 0.0)
        val evs = Events.from(lines)
        val last = lines.last().time
        val out = mutableListOf<Suggestion>()
        returnThreshold(evs, ctx)?.let { out += it }
        min24(evs, ctx, last)?.let { out += it }
        val drops = spontaneousDrops(evs)
        out += dropBursts(drops)
        out += dropPatterns(evs, drops)
        mobileFlips(evs, ctx)?.let { out += it }
        systemRestarts(evs, ctx)?.let { out += it }
        val hours = Duration.between(lines.first().time, last).toMinutes() / 60.0
        return Analysis(out, hours)
    }

    // --- 1. Voltas ao 5 GHz que o Android recusa por sinal fraco -------------------------------

    private fun returnThreshold(evs: List<Ev>, ctx: AnalysisContext): Suggestion? {
        val ok = mutableListOf<Int>()
        val failed = mutableListOf<Int>()
        for ((i, e) in evs.withIndex()) {
            if (e !is ReturnEv) continue
            val next = firstConnectWithin(evs, i, CONNECT_WINDOW_S) ?: continue
            if (next.band == BAND_5) ok += e.rssi5 else failed += e.rssi5
        }
        if (failed.size < MIN_RETURN_FAILURES || ok.size < MIN_RETURN_SUCCESSES) return null
        val bestFail = failed.max()
        val worstOk = ok.min()
        // Só vale se os sinais que falharam são todos piores que os que deram certo.
        if (bestFail >= worstOk) return null
        val newReturn = RuleLimits.clampReturn5(bestFail + 1, ctx.rules.leave5Dbm)
        if (newReturn <= ctx.rules.return5Dbm) return null
        val worstFail = failed.min()
        val failedAt = if (worstFail == bestFail) Msg("an_fail_at_one", bestFail) else Msg("an_fail_at_range", worstFail, bestFail)
        return Suggestion(
            id = "return5",
            title = Msg("an_return5_title"),
            reason = Msg("an_return5_reason", ok.size + failed.size, failed.size, failedAt, ok.size, worstOk),
            change = RuleChange(Param.RETURN5, ctx.rules.return5Dbm, newReturn),
        )
    }

    // --- 2. Saídas do 5 GHz seguidas de muito tempo sem Wi-Fi ----------------------------------

    private fun min24(evs: List<Ev>, ctx: AnalysisContext, lastTime: LocalDateTime): Suggestion? {
        val quick = mutableListOf<Int>()
        val slow = mutableListOf<Int>()
        for ((i, e) in evs.withIndex()) {
            // Só as saídas feitas com a conferência do 2,4 GHz (que registram o sinal visto).
            if (e !is ExitEv || e.best24 == null) continue
            val next = (i + 1 until evs.size).map { evs[it] }.firstOrNull { it is ConnectEv }
            val gapS = if (next != null) {
                Duration.between(e.time, next.time).seconds
            } else {
                Duration.between(e.time, lastTime).seconds
            }
            if (next == null && gapS <= LONG_WITHOUT_WIFI_S) continue // ainda pode reconectar
            if (gapS > LONG_WITHOUT_WIFI_S) slow += e.best24 else quick += e.best24
        }
        if (slow.isEmpty() || quick.isEmpty()) return null
        val maxSlow = slow.max()
        val minQuick = quick.min()
        if (maxSlow >= minQuick) return null
        val newMin = RuleLimits.clampMin24(maxSlow + 1)
        if (newMin <= ctx.rules.min24ToLeaveDbm) return null
        return Suggestion(
            id = "min24",
            title = Msg("an_min24_title"),
            reason = Msg("an_min24_reason", slow.size, maxSlow, quick.size, minQuick),
            change = RuleChange(Param.MIN24, ctx.rules.min24ToLeaveDbm, newMin),
        )
    }

    // --- 3. Quedas em rajadas -----------------------------------------------------------------

    /** Uma queda do Wi-Fi que o app não causou: quando, em que banda e em qual ponto de acesso. */
    private data class Drop(val time: LocalDateTime, val band: Int, val bssid: String?)

    /** Quedas "espontâneas": as que não aconteceram logo depois de uma decisão do próprio app. */
    private fun spontaneousDrops(evs: List<Ev>): List<Drop> {
        val drops = mutableListOf<Drop>()
        var bssid: String? = null
        var band: Int? = null
        var lastRssi: Int? = null
        var lastDecision: LocalDateTime? = null
        var lastDrop: LocalDateTime? = null
        for (e in evs) {
            when (e) {
                is ConnectEv -> {
                    band = e.band
                    bssid = e.bssid
                    lastRssi = e.rssi
                }
                is ExitEv -> lastDecision = e.time
                is ReturnEv -> lastDecision = e.time
                is DisconnectEv -> {
                    val duplicate = lastDrop != null && Duration.between(lastDrop, e.time).seconds in 0..2
                    lastDrop = e.time
                    val d = lastDecision
                    val causedByApp = d != null && Duration.between(d, e.time).seconds in 0..3
                    val b = band
                    val outOfRange = lastRssi?.let { it < OUT_OF_RANGE_DBM } == true
                    if (!duplicate && !causedByApp && !outOfRange && b != null) drops += Drop(e.time, b, bssid)
                }
                else -> {}
            }
        }
        return drops
    }

    private fun dropBursts(drops: List<Drop>): List<Suggestion> {
        val out = mutableListOf<Suggestion>()
        for (b in listOf(BAND_24, BAND_5)) {
            val times = drops.filter { it.band == b }.map { it.time }.sorted()
            var bestCount = 0
            var bestStart: LocalDateTime? = null
            var bestEnd: LocalDateTime? = null
            val days = sortedSetOf<LocalDate>()
            var j = 0
            for (i in times.indices) {
                if (j < i) j = i
                while (j + 1 < times.size && Duration.between(times[i], times[j + 1]).toMinutes() <= BURST_WINDOW_MIN) j++
                val count = j - i + 1
                if (count >= BURST_MIN_DROPS) {
                    days += times[i].toLocalDate()
                    if (count > bestCount) {
                        bestCount = count
                        bestStart = times[i]
                        bestEnd = times[j]
                    }
                }
            }
            val start = bestStart
            val end = bestEnd
            if (start != null && end != null) {
                val label = Msg(if (b == BAND_24) "band_24" else "band_5")
                out += Suggestion(
                    id = "burst-$b",
                    title = Msg("an_burst_title", label),
                    reason = Msg(
                        "an_burst_reason", days.size, label, BURST_MIN_DROPS, bestCount,
                        start.format(HOUR_MIN), end.format(HOUR_MIN), start.format(DAY_MONTH),
                    ),
                )
            }
        }
        return out
    }

    // --- 3b. Quedas concentradas em um ponto da mesh ou em um horário ---------------------------

    private fun dropPatterns(evs: List<Ev>, drops: List<Drop>): List<Suggestion> {
        if (drops.size < PATTERN_MIN_DROPS) return emptyList()
        val out = mutableListOf<Suggestion>()

        // Ponto de acesso (nó da mesh): só vale se a fatia das quedas for bem maior que a das conexões.
        val connects = evs.filterIsInstance<ConnectEv>().mapNotNull { it.bssid }
        if (connects.distinct().size >= 2) {
            val known = drops.mapNotNull { it.bssid }
            val top = known.groupingBy { it }.eachCount().maxByOrNull { it.value }
            if (top != null && known.size * 100 >= drops.size * 85) {
                val dropShare = top.value * 100 / known.size
                val connectShare = connects.count { it == top.key } * 100 / connects.size
                if (top.value >= PATTERN_MIN_NODE_DROPS && dropShare >= NODE_MIN_SHARE &&
                    dropShare >= connectShare + NODE_MIN_EXCESS
                ) {
                    out += Suggestion(
                        id = "drops-node-${top.key}",
                        title = Msg("an_node_title"),
                        reason = Msg("an_node_reason", top.value, known.size, top.key, connectShare),
                    )
                }
            }
        }

        // Horário: a janela de 3 horas (do dia) com mais quedas, em vários dias diferentes.
        var bestHour = -1
        var bestCount = 0
        for (h in 0 until 24) {
            val c = drops.count { (it.time.hour - h + 24) % 24 < PATTERN_WINDOW_H }
            if (c > bestCount) {
                bestCount = c
                bestHour = h
            }
        }
        if (bestHour >= 0 && bestCount * 100 >= drops.size * HOUR_MIN_SHARE) {
            val inWindow = drops.filter { (it.time.hour - bestHour + 24) % 24 < PATTERN_WINDOW_H }
            // Janelas empatadas: começa na hora da primeira queda, e não numa hora sem queda.
            bestHour = (bestHour + inWindow.minOf { (it.time.hour - bestHour + 24) % 24 }) % 24
            val days = inWindow.map { it.time.toLocalDate() }.distinct().size
            if (days >= PATTERN_MIN_DAYS) {
                val end = (bestHour + PATTERN_WINDOW_H) % 24
                out += Suggestion(
                    id = "drops-hour",
                    title = Msg("an_hour_title"),
                    reason = Msg(
                        "an_hour_reason", bestCount, drops.size, "%02d:00".format(bestHour), "%02d:00".format(end), days,
                    ),
                )
            }
        }
        return out
    }

    // --- 4. Internet indo para os dados móveis sem o Wi-Fi cair ---------------------------------

    private fun mobileFlips(evs: List<Ev>, ctx: AnalysisContext): Suggestion? {
        var count = 0
        var lastLoss: LocalDateTime? = null
        for (e in evs) {
            when (e) {
                is DisconnectEv, is NoDefaultEv -> lastLoss = e.time
                is MobileFlipEv -> {
                    val l = lastLoss
                    val afterLoss = l != null && Duration.between(l, e.time).seconds in 0..5
                    if (!afterLoss) count++
                }
                else -> {}
            }
        }
        if (count < MIN_MOBILE_FLIPS) return null
        val reason = Msg(if (ctx.smartWifiOffConfirmed) "an_mobile_confirmed" else "an_mobile_unconfirmed", count)
        return Suggestion(id = "mobile-flips", title = Msg("an_mobile_title"), reason = reason)
    }

    // --- 5. Serviço encerrado pelo Android -----------------------------------------------------

    private fun systemRestarts(evs: List<Ev>, ctx: AnalysisContext): Suggestion? {
        var count = 0
        for ((i, e) in evs.withIndex()) {
            if (e !is ProcessEv) continue
            var relaunch = false
            var serviceStart = false
            for (j in i + 1 until evs.size) {
                val x = evs[j]
                if (Duration.between(e.time, x.time).seconds > 3) break
                if (x is RelaunchEv) relaunch = true
                if (x is ServiceStartEv) serviceStart = true
            }
            // Processo novo com o serviço iniciando sozinho (sem o usuário abrir o app) = reinício do Android.
            if (serviceStart && !relaunch) count++
        }
        if (count < MIN_SYSTEM_RESTARTS) return null
        val reason = Msg(if (!ctx.batteryExempt) "an_restart_no_exempt" else "an_restart_exempt", count)
        return Suggestion(id = "restarts", title = Msg("an_restart_title"), reason = reason)
    }

    // --- util ---------------------------------------------------------------------------------

    /** Primeira conexão que aparece em até [seconds] depois do evento da posição [index]. */
    private fun firstConnectWithin(evs: List<Ev>, index: Int, seconds: Long): ConnectEv? {
        val start = evs[index].time
        for (j in index + 1 until evs.size) {
            val x = evs[j]
            if (Duration.between(start, x.time).seconds > seconds) return null
            if (x is ConnectEv) return x
        }
        return null
    }
}
