package top.felipeschwartz.smartwifi.rules

/**
 * Descobre se o Android encerrou o serviço sem o usuário pedir. O serviço grava "estou vivo" ao
 * iniciar e só apaga isso quando o próprio app o para (botão da tela, idioma). Se na próxima
 * partida a marca ainda estiver lá, o serviço morreu à força, a menos que o celular tenha
 * reiniciado no meio (aí a hora do boot muda e não é culpa do Android nem do app). Código puro.
 */
object ServiceKill {
    /** Diferença máxima, entre dois cálculos da hora do boot, para ainda ser o mesmo boot. */
    const val BOOT_TOLERANCE_MS = 120_000L

    fun wasKilled(wasAlive: Boolean, savedBootMs: Long, currentBootMs: Long): Boolean {
        if (!wasAlive || savedBootMs == 0L) return false
        return kotlin.math.abs(currentBootMs - savedBootMs) <= BOOT_TOLERANCE_MS
    }
}
