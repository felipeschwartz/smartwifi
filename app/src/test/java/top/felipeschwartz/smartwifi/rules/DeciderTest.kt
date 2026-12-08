package top.felipeschwartz.smartwifi.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import top.felipeschwartz.smartwifi.wifi.Band

class DeciderTest {
    private val rules = Rules() // -75 sai, -65 volta, 10 s / 15 s, cooldown 60 s

    // Por padrão o 2,4 GHz está disponível (visto a -60 dBm); os testes novos mudam isso.
    private fun on5(t: Long, rssi: Int, best24: Int? = -60) = Sample(t, Band.GHZ_5, rssi, rssi, best24)
    private fun on24(t: Long, best5: Int?) = Sample(t, Band.GHZ_24, -40, best5)

    @Test
    fun staysWhen5GhzIsGood() {
        val d = Decider()
        for (t in 0L..60_000L step 2_000L) {
            assertEquals(Decision.NONE, d.evaluate(on5(t, -50), rules).decision)
        }
    }

    @Test
    fun leaves5GhzOnlyAfterHoldTime() {
        val d = Decider()
        assertEquals(Decision.NONE, d.evaluate(on5(0, -80), rules).decision)
        assertEquals(Decision.NONE, d.evaluate(on5(9_000, -80), rules).decision)
        assertEquals(Decision.GO_24, d.evaluate(on5(10_000, -80), rules).decision)
    }

    @Test
    fun weakDipThatRecoversDoesNotSwitch() {
        val d = Decider()
        d.evaluate(on5(0, -80), rules)
        d.evaluate(on5(6_000, -80), rules)
        d.evaluate(on5(8_000, -60), rules) // recuperou: zera a espera
        assertEquals(Decision.NONE, d.evaluate(on5(14_000, -80), rules).decision)
        assertEquals(Decision.GO_24, d.evaluate(on5(24_000, -80), rules).decision)
    }

    @Test
    fun sitsExactlyAtLimitDoesNotLeave() {
        val d = Decider()
        d.evaluate(on5(0, -75), rules)
        assertEquals(Decision.NONE, d.evaluate(on5(20_000, -75), rules).decision)
    }

    @Test
    fun returnsTo5GhzOnlyAtOrAboveReturnLimitAfterHold() {
        val d = Decider()
        assertEquals(Decision.NONE, d.evaluate(on24(0, -64), rules).decision)
        assertEquals(Decision.NONE, d.evaluate(on24(10_000, -66), rules).decision) // -66 não basta
        assertEquals(Decision.NONE, d.evaluate(on24(20_000, -65), rules).decision) // começa a contar
        assertEquals(Decision.GO_5, d.evaluate(on24(35_000, -60), rules).decision)
    }

    @Test
    fun hysteresisZoneBetweenLimitsDoesNothing() {
        // -70 está entre -75 e -65: nem sai do 5 GHz, nem volta a ele.
        val d = Decider()
        for (t in 0L..120_000L step 2_000L) {
            assertEquals(Decision.NONE, d.evaluate(on5(t, -70), rules).decision)
            assertEquals(Decision.NONE, d.evaluate(on24(t + 1, -70), rules).decision)
        }
    }

    @Test
    fun noFreshScanOnLeavesNothing() {
        val d = Decider()
        for (t in 0L..60_000L step 2_000L) {
            assertEquals(Decision.NONE, d.evaluate(on24(t, null), rules).decision)
        }
    }

    @Test
    fun cooldownBlocksSecondSwitch() {
        val d = Decider()
        d.evaluate(on5(0, -80), rules)
        assertEquals(Decision.GO_24, d.evaluate(on5(10_000, -80), rules).decision)
        d.onSwitched(10_000)
        // 5 GHz ficou bom logo depois, mas ainda no intervalo mínimo
        for (t in 12_000L..69_000L step 3_000L) {
            assertEquals(Decision.NONE, d.evaluate(on24(t, -50), rules).decision)
        }
        // passado o intervalo (60 s), começa a contar a espera de 15 s
        assertEquals(Decision.NONE, d.evaluate(on24(70_000, -50), rules).decision)
        assertEquals(Decision.GO_5, d.evaluate(on24(85_000, -50), rules).decision)
    }

    @Test
    fun unstableConnectionResetsTimers() {
        val d = Decider()
        d.evaluate(on5(0, -80), rules)
        d.evaluate(Sample(6_000, null, null, null), rules) // a meio de uma troca / desconectado
        assertEquals(Decision.NONE, d.evaluate(on5(10_000, -80), rules).decision) // recomeça
        assertEquals(Decision.GO_24, d.evaluate(on5(20_000, -80), rules).decision)
    }

    @Test
    fun resetRestartsTheWaitingTime() {
        val d = Decider()
        d.evaluate(on5(0, -80), rules)
        d.reset() // a tela apagou e ligou de novo
        assertEquals(Decision.NONE, d.evaluate(on5(60_000, -80), rules).decision) // recomeça a contar
        assertEquals(Decision.GO_24, d.evaluate(on5(70_000, -80), rules).decision)
    }

    @Test
    fun customLimitsAreRespected() {
        val d = Decider()
        val strict = Rules(leave5Dbm = -60, holdLeaveMs = 0)
        assertEquals(Decision.GO_24, d.evaluate(on5(0, -65), strict).decision)
    }

    // --- Só sai do 5 GHz se o 2,4 GHz estiver disponível ---

    @Test
    fun staysOn5GhzWhen24GhzDidNotAppearInTheScan() {
        val d = Decider()
        d.evaluate(on5(0, -86, best24 = null), rules)
        val out = d.evaluate(on5(10_000, -86, best24 = null), rules)
        assertEquals(Decision.STAY_5, out.decision)
        assertTrue("2,4 GHz" in out.reason)
    }

    @Test
    fun staysOn5GhzWhen24GhzIsTooWeak() {
        val d = Decider()
        d.evaluate(on5(0, -86, best24 = -85), rules)
        assertEquals(Decision.STAY_5, d.evaluate(on5(10_000, -86, best24 = -85), rules).decision)
    }

    @Test
    fun blockedNoticeIsGivenOnlyOncePerEpisode() {
        val d = Decider()
        d.evaluate(on5(0, -86, best24 = null), rules)
        assertEquals(Decision.STAY_5, d.evaluate(on5(10_000, -86, best24 = null), rules).decision)
        for (t in 12_000L..60_000L step 2_000L) {
            assertEquals(Decision.NONE, d.evaluate(on5(t, -86, best24 = null), rules).decision)
        }
        // O 5 GHz melhora e depois piora de novo: é um episódio novo, avisa outra vez.
        d.evaluate(on5(62_000, -60), rules)
        d.evaluate(on5(64_000, -86, best24 = null), rules)
        assertEquals(Decision.STAY_5, d.evaluate(on5(74_000, -86, best24 = null), rules).decision)
    }

    @Test
    fun leavesAsSoonAs24GhzAppearsAfterBeingBlocked() {
        val d = Decider()
        d.evaluate(on5(0, -86, best24 = null), rules)
        d.evaluate(on5(10_000, -86, best24 = null), rules) // fica no 5 GHz
        d.evaluate(on5(30_000, -86, best24 = null), rules)
        // O 2,4 GHz aparece: a espera já tinha passado, então sai na hora.
        val out = d.evaluate(on5(32_000, -86, best24 = -70), rules)
        assertEquals(Decision.GO_24, out.decision)
        assertTrue("-70" in out.reason)
    }

    @Test
    fun exactlyAtTheMinimumFor24GhzIsAllowed() {
        val d = Decider()
        d.evaluate(on5(0, -86, best24 = -80), rules)
        assertEquals(Decision.GO_24, d.evaluate(on5(10_000, -86, best24 = -80), rules).decision)
    }

    @Test
    fun customMinimumFor24GhzIsRespected() {
        val lenient = Rules(min24ToLeaveDbm = -90, holdLeaveMs = 0)
        assertEquals(Decision.GO_24, Decider().evaluate(on5(0, -86, best24 = -88), lenient).decision)
        val strict = Rules(min24ToLeaveDbm = -60, holdLeaveMs = 0)
        assertEquals(Decision.STAY_5, Decider().evaluate(on5(0, -86, best24 = -70), strict).decision)
    }

    @Test
    fun returnTo5GhzDoesNotDependOnThe24Check() {
        val d = Decider()
        d.evaluate(Sample(0, Band.GHZ_24, -40, -50, best24Dbm = null), rules)
        assertEquals(Decision.GO_5, d.evaluate(Sample(15_000, Band.GHZ_24, -40, -50, best24Dbm = null), rules).decision)
    }
}
