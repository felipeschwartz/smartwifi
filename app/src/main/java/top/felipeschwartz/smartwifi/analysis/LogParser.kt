package top.felipeschwartz.smartwifi.analysis

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Uma linha do log em arquivo: a hora e o texto. */
data class LogLine(val time: LocalDateTime, val text: String)

/**
 * Lê as linhas do log em arquivo do app (`yyyy-MM-dd HH:mm:ss  texto`). Linhas que não seguem
 * esse formato são ignoradas. O resultado vem em ordem de hora.
 */
object LogParser {
    private val LINE = Regex("""^(\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2})\s{2}(.*)$""")
    private val FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    fun parse(lines: List<String>): List<LogLine> =
        lines.mapNotNull { line ->
            val m = LINE.find(line) ?: return@mapNotNull null
            try {
                LogLine(LocalDateTime.parse(m.groupValues[1], FORMAT), m.groupValues[2])
            } catch (e: Exception) {
                null
            }
        }.sortedBy { it.time }
}
