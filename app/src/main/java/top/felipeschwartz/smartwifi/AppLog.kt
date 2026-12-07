package top.felipeschwartz.smartwifi

import android.content.Context
import android.util.Log
import androidx.compose.runtime.mutableStateListOf
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Log compartilhado entre a tela e o serviço em segundo plano.
 *
 * - [lines] é o que a tela mostra (mais recente primeiro, até 300 linhas).
 * - Cada linha também é gravada em arquivo (com data), para sobreviver quando o Android
 *   encerrar o processo. O arquivo é girado em 512 KB: o anterior fica em smartwifi.log.1,
 *   então o histórico ocupa no máximo cerca de 1 MB.
 * - Chame [init] antes de usar (tela e serviço fazem isso ao iniciar).
 */
object AppLog {
    val lines = mutableStateListOf<String>()

    private const val TAG = "SmartWifi"
    private const val LOG_NAME = "smartwifi.log"
    private const val OLD_NAME = "smartwifi.log.1"
    private const val EXPORT_NAME = "smartwifi-log-completo.txt"
    private const val MAX_BYTES = 512 * 1024L
    private const val MAX_LINES_ON_SCREEN = 300

    private val shortFormat = DateTimeFormatter.ofPattern("HH:mm:ss")
    private val fullFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    private var dir: File? = null

    /** Prepara o arquivo e recarrega as últimas linhas gravadas. Pode ser chamado várias vezes. */
    @Synchronized
    fun init(context: Context) {
        if (dir != null) return
        dir = context.applicationContext.filesDir
        lines.addAll(readTail(200)) // já vêm do mais recente para o mais antigo
        add("PROCESSO: o app iniciou (processo novo).")
    }

    @Synchronized
    fun add(msg: String) {
        Log.i(TAG, msg)
        val now = LocalDateTime.now()
        lines.add(0, "${now.format(shortFormat)}  $msg")
        if (lines.size > MAX_LINES_ON_SCREEN) lines.removeAt(lines.lastIndex)
        writeToFile("${now.format(fullFormat)}  $msg")
    }

    /** Junta o arquivo anterior e o atual em um só, pronto para compartilhar. */
    @Synchronized
    fun exportFile(): File? {
        val d = dir ?: return null
        return try {
            val out = File(d, EXPORT_NAME)
            out.writeText("")
            File(d, OLD_NAME).takeIf { it.exists() }?.let { out.appendText(it.readText()) }
            File(d, LOG_NAME).takeIf { it.exists() }?.let { out.appendText(it.readText()) }
            out
        } catch (e: Exception) {
            Log.w(TAG, "falha ao exportar o log: ${e.message}")
            null
        }
    }

    /** Todas as linhas gravadas (arquivo anterior + atual), da mais antiga para a mais recente. */
    @Synchronized
    fun readAllLines(): List<String> {
        val d = dir ?: return emptyList()
        return try {
            val old = File(d, OLD_NAME).takeIf { it.exists() }?.readLines().orEmpty()
            val cur = File(d, LOG_NAME).takeIf { it.exists() }?.readLines().orEmpty()
            old + cur
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Apaga o log da tela e os arquivos. */
    @Synchronized
    fun clear() {
        lines.clear()
        dir?.let {
            File(it, LOG_NAME).delete()
            File(it, OLD_NAME).delete()
            File(it, EXPORT_NAME).delete()
        }
    }

    private fun readTail(n: Int): List<String> {
        val f = File(dir ?: return emptyList(), LOG_NAME)
        if (!f.exists()) return emptyList()
        return try {
            f.readLines().takeLast(n).reversed()
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun writeToFile(line: String) {
        val d = dir ?: return
        try {
            val f = File(d, LOG_NAME)
            if (f.exists() && f.length() > MAX_BYTES) {
                val old = File(d, OLD_NAME)
                old.delete()
                f.renameTo(old)
            }
            File(d, LOG_NAME).appendText(line + "\n")
        } catch (e: Exception) {
            Log.w(TAG, "falha ao gravar o log: ${e.message}")
        }
    }
}
