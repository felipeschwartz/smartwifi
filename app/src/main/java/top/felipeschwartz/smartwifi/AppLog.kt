package top.felipeschwartz.smartwifi

import android.util.Log
import androidx.compose.runtime.mutableStateListOf
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Log em memória compartilhado entre a tela e o serviço em segundo plano.
 * Vive enquanto o processo do app viver (o serviço ajuda a manter o processo vivo).
 */
object AppLog {
    val lines = mutableStateListOf<String>()

    private val format = DateTimeFormatter.ofPattern("HH:mm:ss")

    fun add(msg: String) {
        Log.i("SmartWifi", msg)
        lines.add(0, "${LocalTime.now().format(format)}  $msg")
        if (lines.size > 300) lines.removeAt(lines.lastIndex)
    }
}
