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
        out += dropBursts(evs)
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
        val failedAt = if (worstFail == bestFail) "$bestFail dBm" else "entre $worstFail e $bestFail dBm"
        return Suggestion(
            id = "return5",
            title = "Voltas ao 5 GHz com sinal fraco demais",
            reason = "Das ${ok.size + failed.size} voltas ao 5 GHz, ${failed.size} falharam (o Android reconectou no " +
                "2,4 GHz), com o 5 GHz visto $failedAt. As ${ok.size} que deram certo foram com o 5 GHz a partir de " +
                "$worstOk dBm. Subir o limite de volta evita tentar com um sinal que o Android recusa (cada tentativa " +
                "derruba o Wi-Fi por alguns segundos).",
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
            title = "Saídas do 5 GHz que deixaram o celular sem Wi-Fi",
            reason = "${slow.size} saída(s) do 5 GHz levaram mais de 5 minutos para conectar no 2,4 GHz, com o 2,4 GHz " +
                "visto a até $maxSlow dBm. As ${quick.size} que conectaram rápido tinham o 2,4 GHz a partir de $minQuick dBm. " +
                "Subir o mínimo do 2,4 GHz faz o app ficar no 5 GHz nesses casos, em vez de ficar sem Wi-Fi.",
            change = RuleChange(Param.MIN24, ctx.rules.min24ToLeaveDbm, newMin),
        )
    }

    // --- 3. Quedas em rajadas -----------------------------------------------------------------

    private fun dropBursts(evs: List<Ev>): List<Suggestion> {
        // Quedas "espontâneas": as que não aconteceram logo depois de uma decisão do próprio app.
        val drops = mutableListOf<Pair<LocalDateTime, Int>>()
        var band: Int? = null
        var lastRssi: Int? = null
        var lastDecision: LocalDateTime? = null
        var lastDrop: LocalDateTime? = null
        for (e in evs) {
            when (e) {
                is ConnectEv -> {
                    band = e.band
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
                    if (!duplicate && !causedByApp && !outOfRange && b != null) drops += e.time to b
                }
                else -> {}
            }
        }
        val out = mutableListOf<Suggestion>()
        for (b in listOf(BAND_24, BAND_5)) {
            val times = drops.filter { it.second == b }.map { it.first }.sorted()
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
                val label = if (b == BAND_24) "2,4 GHz" else "5 GHz"
                out += Suggestion(
                    id = "burst-$b",
                    title = "Quedas do Wi-Fi em rajadas no $label",
                    reason = "Em ${days.size} dia(s) o Wi-Fi do $label caiu sozinho $BURST_MIN_DROPS vezes ou mais em até 3 horas. " +
                        "A maior rajada foi de $bestCount quedas, entre ${start.format(HOUR_MIN)} e ${end.format(HOUR_MIN)} " +
                        "de ${start.format(DAY_MONTH)}. Isso costuma vir do roteador ou da mesh, e não do app: vale falar com a " +
                        "operadora levando esses horários.",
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
        val reason = if (ctx.smartWifiOffConfirmed) {
            "A internet passou $count vezes para os dados móveis sem o Wi-Fi cair, mesmo com o \"Wi-Fi inteligente\" marcado " +
                "como desativado. Confira se a opção está mesmo desligada nas configurações do Wi-Fi da Samsung."
        } else {
            "A internet passou $count vezes para os dados móveis sem o Wi-Fi cair. Costuma ser o \"Wi-Fi inteligente\" " +
                "da Samsung (trocar para dados móveis quando o Wi-Fi está ruim). Desative-o nas configurações do Wi-Fi."
        }
        return Suggestion(id = "mobile-flips", title = "Internet indo para os dados móveis", reason = reason)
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
        val reason = if (!ctx.batteryExempt) {
            "O Android encerrou o app $count vezes e o serviço voltou sozinho. O app não está isento da otimização de " +
                "bateria: isente-o em \"Ajustes da automação\" para isso acontecer menos."
        } else {
            "O Android encerrou o app $count vezes e o serviço voltou sozinho, mesmo com a isenção da otimização de " +
                "bateria. É a gestão de memória do aparelho; se a troca falhar nesses momentos, avise."
        }
        return Suggestion(id = "restarts", title = "O Android encerrou o serviço", reason = reason)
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
