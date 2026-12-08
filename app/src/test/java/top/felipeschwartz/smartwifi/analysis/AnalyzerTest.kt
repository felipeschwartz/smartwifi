package top.felipeschwartz.smartwifi.analysis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import top.felipeschwartz.smartwifi.rules.Rules
import java.time.LocalTime
import java.time.format.DateTimeFormatter

class AnalyzerTest {
    private val ctx = AnalysisContext(Rules(), batteryExempt = false, smartWifiOffConfirmed = false)

    // Como no S23 Ultra: limite de volta em -75 dBm (o padrão do app já é -65).
    private val loose = ctx.copy(rules = Rules(return5Dbm = -75))

    // ---- ajudantes: linhas no formato real do log em arquivo ----

    private fun at(day: Int, t: String, plusS: Long = 0): String =
        "2026-12-%02d %s".format(day, LocalTime.parse(t).plusSeconds(plusS).format(DateTimeFormatter.ofPattern("HH:mm:ss")))

    private fun lines(entries: List<Pair<String, String>>): List<LogLine> =
        LogParser.parse(entries.map { "${it.first}  ${it.second}" })

    private fun returnTo5(day: Int, t: String, rssi: Int, ok: Boolean) = listOf(
        at(day, t) to "AUTO: 5 GHz visto a $rssi dBm (mínimo -75) há 6 s: preferir 5 GHz",
        at(day, t, 5) to (
            if (ok) "REDE: Schwartz_5G em 5 GHz, $rssi dBm, bssid 88:8e:68:c8:fa:78, link 648 Mbps, internet validada"
            else "REDE: Schwartz em 2,4 GHz, -53 dBm, bssid 88:8e:68:c8:fa:74, link 78 Mbps, internet validada"
        ),
    )

    private fun exitTo24(day: Int, t: String, best24: Int?, reconnectAfterS: Long?): List<Pair<String, String>> {
        val tail = if (best24 != null) ", 2,4 GHz visto a $best24 dBm" else ""
        val out = mutableListOf(
            at(day, t) to "AUTO: 5 GHz a -86 dBm (limite -85) há 6 s$tail: preferir 2,4 GHz",
            at(day, t, 1) to "REDE: Wi-Fi desconectado.",
        )
        if (reconnectAfterS != null) {
            out += at(day, t, reconnectAfterS) to
                "REDE: Schwartz em 2,4 GHz, -60 dBm, bssid 88:8e:68:c8:fa:74, link 78 Mbps, internet validada"
        }
        return out
    }

    private val on24 = "REDE: Schwartz em 2,4 GHz, -65 dBm, bssid 88:8e:68:c8:fa:74, link 78 Mbps, internet validada"
    private val drop = "REDE: Wi-Fi desconectado."

    // ---- leitura do log ----

    @Test
    fun parserIgnoresGarbageAndSortsByTime() {
        val parsed = LogParser.parse(
            listOf(
                "2026-12-02 10:00:05  AUTO: ativo (tela ligou).",
                "linha sem data",
                "10:00:03  linha só com hora",
                "2026-12-02 10:00:01  PROCESSO: o app iniciou (processo novo).",
                "",
            )
        )
        assertEquals(2, parsed.size)
        assertEquals("PROCESSO: o app iniciou (processo novo).", parsed[0].text)
    }

    @Test
    fun emptyLogGivesNoSuggestions() {
        val a = Analyzer.analyze(emptyList(), ctx)
        assertTrue(a.suggestions.isEmpty())
        assertEquals(0.0, a.spanHours, 0.0)
    }

    // ---- 1. voltas ao 5 GHz ----

    private fun returnsLog(vararg okRssi: Int, failedRssi: Int? = -66): List<LogLine> {
        val e = mutableListOf<Pair<String, String>>()
        okRssi.forEachIndexed { i, r -> e += returnTo5(4, "06:%02d:00".format(10 + i * 10), r, ok = true) }
        if (failedRssi != null) e += returnTo5(5, "14:56:51", failedRssi, ok = false)
        return lines(e)
    }

    @Test
    fun suggestsRaisingReturnLimitWhenWeakReturnsFail() {
        val s = Analyzer.analyze(returnsLog(-56, -56, -42, -58), loose).suggestions.single { it.id == "return5" }
        assertEquals(RuleChange(Param.RETURN5, -75, -65), s.change)
        assertEquals("an_return5_reason", s.reason.key)
        assertEquals(5, s.reason.args[0]) // voltas
        assertEquals(1, s.reason.args[1]) // falhas
    }

    @Test
    fun noReturnSuggestionWhenLimitIsAlreadyStrict() {
        val strict = ctx.copy(rules = Rules(return5Dbm = -65))
        assertTrue(Analyzer.analyze(returnsLog(-56, -56, -42, -58), strict).suggestions.none { it.id == "return5" })
    }

    @Test
    fun noReturnSuggestionWithFewSuccesses() {
        assertTrue(Analyzer.analyze(returnsLog(-56, -42), loose).suggestions.none { it.id == "return5" })
    }

    @Test
    fun noReturnSuggestionWithoutFailures() {
        assertTrue(Analyzer.analyze(returnsLog(-56, -56, -42, -58, failedRssi = null), loose).suggestions.none { it.id == "return5" })
    }

    @Test
    fun noReturnSuggestionWhenFailureIsBetterThanASuccess() {
        // falhou a -50 e deu certo a -58: o sinal não explica, então não sugere
        assertTrue(Analyzer.analyze(returnsLog(-58, -56, -42, failedRssi = -50), loose).suggestions.none { it.id == "return5" })
    }

    // ---- 2. saídas que deixam sem Wi-Fi ----

    @Test
    fun suggestsRaisingMin24WhenAVisible24GhzDidNotConnect() {
        val e = mutableListOf<Pair<String, String>>()
        e += exitTo24(4, "06:00:00", best24 = -60, reconnectAfterS = 5)
        e += exitTo24(4, "08:00:00", best24 = -62, reconnectAfterS = 6)
        e += exitTo24(4, "14:00:00", best24 = -78, reconnectAfterS = 1200) // 20 min sem Wi-Fi
        val s = Analyzer.analyze(lines(e), ctx).suggestions.single { it.id == "min24" }
        assertEquals(RuleChange(Param.MIN24, -80, -77), s.change)
    }

    @Test
    fun oldStyleExitsWithoutTheSeen24GhzAreNotUsed() {
        val e = mutableListOf<Pair<String, String>>()
        e += exitTo24(4, "06:00:00", best24 = null, reconnectAfterS = 5)
        e += exitTo24(4, "14:00:00", best24 = null, reconnectAfterS = 1200)
        assertTrue(Analyzer.analyze(lines(e), ctx).suggestions.none { it.id == "min24" })
    }

    @Test
    fun noMin24SuggestionWhenAllExitsWereSlow() {
        val e = mutableListOf<Pair<String, String>>()
        e += exitTo24(4, "06:00:00", best24 = -75, reconnectAfterS = 900)
        e += exitTo24(4, "14:00:00", best24 = -78, reconnectAfterS = 1200)
        assertTrue(Analyzer.analyze(lines(e), ctx).suggestions.none { it.id == "min24" })
    }

    @Test
    fun anExitStillWaitingToReconnectIsNotCountedAsSlow() {
        val e = mutableListOf<Pair<String, String>>()
        e += exitTo24(4, "06:00:00", best24 = -60, reconnectAfterS = 5)
        e += exitTo24(4, "14:00:00", best24 = -78, reconnectAfterS = null)
        e += at(4, "14:01:00") to "AUTO: ativo (tela ligou)." // o log acaba 60 s depois da saída
        assertTrue(Analyzer.analyze(lines(e), ctx).suggestions.none { it.id == "min24" })
    }

    // ---- 3. quedas em rajadas ----

    private fun dropsLog(count: Int, spacingS: Long = 600): List<LogLine> {
        val e = mutableListOf(at(3, "21:00:00") to on24)
        for (i in 0 until count) {
            e += at(3, "22:00:00", i * spacingS) to drop
            e += at(3, "22:00:00", i * spacingS + 3) to on24
        }
        return lines(e)
    }

    @Test
    fun dropsWithVeryWeakSignalAreLeavingHomeNotNetworkFailures() {
        val weak = "REDE: Schwartz em 2,4 GHz, -85 dBm, bssid 88:8e:68:c8:fa:74, link 6 Mbps, internet validada"
        val e = mutableListOf(at(3, "21:00:00") to on24)
        for (i in 0 until 8) {
            e += at(3, "22:00:00", i * 600L) to weak
            e += at(3, "22:00:00", i * 600L + 5) to drop
            e += at(3, "22:00:00", i * 600L + 20) to on24
        }
        assertTrue(Analyzer.analyze(lines(e), ctx).suggestions.none { it.id == "burst-24" })
    }

    @Test
    fun zeroedBssidCopiesOfAConnectionAreIgnored() {
        val zero = "REDE: Schwartz_5G em 5 GHz, -60 dBm, bssid 00:00:00:00:00:00, link 648 Mbps, internet validada"
        val real = "REDE: Schwartz_5G em 5 GHz, -60 dBm, bssid 88:8e:68:c8:fa:78, link 648 Mbps, internet validada"
        val evs = Events.from(lines(listOf(at(3, "10:00:00") to zero, at(3, "10:00:00") to real)))
        assertEquals(1, evs.count { it is ConnectEv })
    }

    @Test
    fun reportsABurstOfDropsOn24Ghz() {
        val s = Analyzer.analyze(dropsLog(7), ctx).suggestions.single { it.id == "burst-24" }
        assertNull(s.change)
        assertEquals("an_burst_reason", s.reason.key)
        assertEquals(7, s.reason.args[3]) // quedas na maior rajada
    }

    @Test
    fun fewDropsAreNotABurst() {
        assertTrue(Analyzer.analyze(dropsLog(5), ctx).suggestions.none { it.id.startsWith("burst") })
    }

    @Test
    fun dropsSpreadOverManyHoursAreNotABurst() {
        // 7 quedas, uma a cada 40 min: nunca 6 dentro de 3 horas
        assertTrue(Analyzer.analyze(dropsLog(7, spacingS = 2400), ctx).suggestions.none { it.id.startsWith("burst") })
    }

    @Test
    fun dropsCausedByTheAppDecisionAreNotCounted() {
        val e = mutableListOf(at(3, "21:00:00") to "REDE: Schwartz_5G em 5 GHz, -80 dBm, bssid 88:8e:68:c8:fa:78, link 100 Mbps, internet validada")
        for (i in 0 until 8) {
            e += exitTo24(3, "22:00:00".let { LocalTime.parse(it).plusMinutes(i * 5L).toString() + ":00" }.take(8), best24 = -60, reconnectAfterS = null)
        }
        assertTrue(Analyzer.analyze(lines(e), ctx).suggestions.none { it.id.startsWith("burst") })
    }

    // ---- 4. internet nos dados móveis sem queda ----

    private fun flipsLog(flips: Int, withDropBefore: Boolean): List<LogLine> {
        val e = mutableListOf<Pair<String, String>>()
        for (i in 0 until flips) {
            val t = at(3, "20:00:00", i * 120L)
            if (withDropBefore) e += t to drop
            e += at(3, "20:00:00", i * 120L + 1) to "INTERNET: agora sai pelo dados móveis."
        }
        return lines(e)
    }

    @Test
    fun suggestsDisablingSmartWifiWhenInternetKeepsGoingToMobileData() {
        val s = Analyzer.analyze(flipsLog(6, withDropBefore = false), ctx).suggestions.single { it.id == "mobile-flips" }
        assertEquals("an_mobile_unconfirmed", s.reason.key)
    }

    @Test
    fun textChangesWhenSmartWifiWasConfirmedOff() {
        val confirmed = ctx.copy(smartWifiOffConfirmed = true)
        val s = Analyzer.analyze(flipsLog(6, withDropBefore = false), confirmed).suggestions.single { it.id == "mobile-flips" }
        assertEquals("an_mobile_confirmed", s.reason.key)
    }

    @Test
    fun flipsRightAfterAWifiDropAreNotCounted() {
        assertTrue(Analyzer.analyze(flipsLog(8, withDropBefore = true), ctx).suggestions.none { it.id == "mobile-flips" })
    }

    @Test
    fun fewFlipsAreNotReported() {
        assertTrue(Analyzer.analyze(flipsLog(4, withDropBefore = false), ctx).suggestions.none { it.id == "mobile-flips" })
    }

    // ---- 5. serviço encerrado pelo Android ----

    private fun restartsLog(systemRestarts: Int, userRelaunches: Int): List<LogLine> {
        val e = mutableListOf<Pair<String, String>>()
        var n = 0
        repeat(systemRestarts) {
            val t = at(3, "10:00:00", n++ * 3600L)
            e += t to "PROCESSO: o app iniciou (processo novo)."
            e += t to "AUTO: serviço iniciado."
        }
        repeat(userRelaunches) {
            val t = at(3, "10:00:00", n++ * 3600L)
            e += t to "PROCESSO: o app iniciou (processo novo)."
            e += at(3, "10:00:00", n * 3600L - 3600L + 1) to "AUTO: religando o serviço."
            e += at(3, "10:00:00", n * 3600L - 3600L + 1) to "AUTO: serviço iniciado."
        }
        return lines(e)
    }

    @Test
    fun suggestsBatteryExemptionAfterRepeatedSystemRestarts() {
        val s = Analyzer.analyze(restartsLog(2, 0), ctx).suggestions.single { it.id == "restarts" }
        assertEquals("an_restart_no_exempt", s.reason.key)
    }

    @Test
    fun textChangesWhenAlreadyExempt() {
        val s = Analyzer.analyze(restartsLog(3, 0), ctx.copy(batteryExempt = true)).suggestions.single { it.id == "restarts" }
        assertEquals("an_restart_exempt", s.reason.key)
    }

    @Test
    fun aSingleRestartOrUserRelaunchesAreNotReported() {
        assertTrue(Analyzer.analyze(restartsLog(1, 0), ctx).suggestions.none { it.id == "restarts" })
        assertTrue(Analyzer.analyze(restartsLog(0, 4), ctx).suggestions.none { it.id == "restarts" })
    }

    // ---- faixas seguras ----

    @Test
    fun limitsKeepTheHysteresisAndTheRanges() {
        assertEquals(-65, RuleLimits.clampReturn5(-65, leave5 = -75))
        assertEquals(-50, RuleLimits.clampReturn5(-10, leave5 = -75))   // acima da faixa
        assertEquals(-75, RuleLimits.clampReturn5(-100, leave5 = -90))  // abaixo da faixa
        assertEquals(-70, RuleLimits.clampReturn5(-80, leave5 = -75).coerceAtMost(-70)) // histerese de 5 dBm
        assertEquals(-90, RuleLimits.clampMin24(-120))
        assertEquals(-65, RuleLimits.clampMin24(-10))
    }

    @Test
    fun checkRejectsValuesOutsideTheRanges() {
        assertNull(RuleLimits.check(Rules()))
        assertNotNull(RuleLimits.check(Rules(leave5Dbm = -95)))
        assertNotNull(RuleLimits.check(Rules(return5Dbm = -40)))
        assertNotNull(RuleLimits.check(Rules(leave5Dbm = -70, return5Dbm = -72)))
        assertNotNull(RuleLimits.check(Rules(min24ToLeaveDbm = -60)))
    }

    @Test
    fun appliedChangeOnlyTouchesItsParameter() {
        val r = Rules().withChange(RuleChange(Param.RETURN5, -75, -65))
        assertEquals(-65, r.return5Dbm)
        assertEquals(Rules().leave5Dbm, r.leave5Dbm)
        assertEquals(Rules().min24ToLeaveDbm, r.min24ToLeaveDbm)
    }

    @Test
    fun spanIsTheTimeCoveredByTheLog() {
        val a = Analyzer.analyze(lines(listOf(at(3, "10:00:00") to "AUTO: ativo (tela ligou).", at(4, "10:00:00") to "AUTO: em espera (tela apagou).")), ctx)
        assertEquals(24.0, a.spanHours, 0.01)
    }

    // ---- regra 6: quedas concentradas em um ponto da mesh ou em um horário ----

    private fun conn(bssid: String) =
        "REDE: Schwartz em 2,4 GHz, -60 dBm, bssid $bssid, link 78 Mbps, internet validada"

    private val nodeA = "88:8e:68:c8:fa:74"
    private val nodeB = "aa:bb:cc:dd:ee:01"

    /** Quedas sempre depois de conectar no ponto [bad]; o ponto [good] só aparece em conexões sem queda. */
    private fun nodeLog(drops: Int, bad: String = nodeB, good: String = nodeA): List<LogLine> {
        val e = mutableListOf<Pair<String, String>>()
        for (i in 0 until 20) e += at(3, "08:00:00", i * 60L) to conn(good)
        for (i in 0 until drops) {
            e += at(4, "10:00:00", i * 600L) to conn(bad)
            e += at(4, "10:00:00", i * 600L + 300) to drop
        }
        return lines(e)
    }

    @Test
    fun reportsAMeshPointThatConcentratesTheDrops() {
        val s = Analyzer.analyze(nodeLog(8), ctx).suggestions.single { it.id.startsWith("drops-node") }
        assertEquals("an_node_title", s.title.key)
        assertEquals(8, s.reason.args[0])  // quedas no ponto
        assertEquals(8, s.reason.args[1])  // quedas com ponto conhecido
        assertEquals(nodeB, s.reason.args[2])
        assertNull(s.change)
    }

    @Test
    fun doesNotBlameAMeshPointWithTooFewDrops() {
        assertTrue(Analyzer.analyze(nodeLog(7), ctx).suggestions.none { it.id.startsWith("drops-node") })
    }

    @Test
    fun doesNotBlameTheMainPointJustBecauseItIsUsedTheMost() {
        // As quedas são do ponto principal, que também tem a maior parte das conexões: sem excesso.
        val e = mutableListOf<Pair<String, String>>()
        for (i in 0 until 4) e += at(3, "08:00:00", i * 60L) to conn(nodeB)
        for (i in 0 until 26) e += at(3, "09:00:00", i * 60L) to conn(nodeA)
        for (i in 0 until 8) {
            e += at(4, "10:00:00", i * 600L) to conn(nodeA)
            e += at(4, "10:00:00", i * 600L + 300) to drop
        }
        assertTrue(Analyzer.analyze(lines(e), ctx).suggestions.none { it.id.startsWith("drops-node") })
    }

    @Test
    fun reportsDropsAtTheSameTimeOfDayOnDifferentDays() {
        val e = mutableListOf<Pair<String, String>>()
        for (day in 3..6) for (k in 0 until 3) {
            e += at(day, "03:00:00", k * 3000L) to conn(nodeA)
            e += at(day, "03:00:00", k * 3000L + 100) to drop
        }
        val s = Analyzer.analyze(lines(e), ctx).suggestions.single { it.id == "drops-hour" }
        assertEquals("an_hour_title", s.title.key)
        assertEquals(12, s.reason.args[0])
        assertEquals("03:00", s.reason.args[2])
        assertEquals("06:00", s.reason.args[3])
        assertEquals(4, s.reason.args[4]) // dias
    }

    @Test
    fun doesNotReportAFixedHourWhenAllDropsAreOnOneDay() {
        val e = mutableListOf<Pair<String, String>>()
        for (k in 0 until 9) {
            e += at(3, "03:00:00", k * 600L) to conn(nodeA)
            e += at(3, "03:00:00", k * 600L + 100) to drop
        }
        assertTrue(Analyzer.analyze(lines(e), ctx).suggestions.none { it.id == "drops-hour" })
    }

    @Test
    fun doesNotReportAFixedHourWhenDropsAreSpreadOverTheDay() {
        val e = mutableListOf<Pair<String, String>>()
        var n = 0
        for (day in 3..5) for (hour in listOf("01:00:00", "07:00:00", "13:00:00", "19:00:00")) {
            e += at(day, hour) to conn(nodeA)
            e += at(day, hour, 100) to drop
            n++
        }
        assertTrue(n >= 8)
        assertTrue(Analyzer.analyze(lines(e), ctx).suggestions.none { it.id == "drops-hour" })
    }
}
