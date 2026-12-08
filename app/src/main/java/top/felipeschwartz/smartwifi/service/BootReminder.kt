package top.felipeschwartz.smartwifi.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import top.felipeschwartz.smartwifi.R
import top.felipeschwartz.smartwifi.AppLog
import top.felipeschwartz.smartwifi.MainActivity

/**
 * Depois de reiniciar o celular o serviço não volta sozinho (o Android só deixa iniciá-lo com
 * o app aberto, a menos que a localização esteja liberada o tempo todo). Então mostramos uma
 * notificação pedindo para abrir o app; ao abrir, a tela religa o serviço.
 */
object BootReminder {
    private const val CHANNEL_ID = "smartwifi_reminder"
    private const val NOTIF_ID = 2

    fun show(context: Context) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            AppLog.add("BOOT: sem permissão de notificações, não deu para avisar o usuário.")
            return
        }
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Lembretes do Smart Wifi", NotificationManager.IMPORTANCE_HIGH)
        )
        val open = PendingIntent.getActivity(
            context,
            1,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_wifi)
            .setContentTitle("Smart Wifi parado")
            .setContentText("O celular reiniciou. Toque para abrir o app e reativar a troca automática de rede.")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("O celular reiniciou. Toque para abrir o app e reativar a troca automática de rede.")
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        nm.notify(NOTIF_ID, notification)
    }

    /** Remove o lembrete (chamado quando o serviço volta a rodar). */
    fun cancel(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(NOTIF_ID)
    }
}
