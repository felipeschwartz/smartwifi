package top.felipeschwartz.smartwifi.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import top.felipeschwartz.smartwifi.AppLog
import top.felipeschwartz.smartwifi.wifi.PairStore

/** Recebe o aviso de que o celular terminou de ligar e lembra o usuário de abrir o app. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        // Só avisa se o usuário tinha deixado a automação ligada.
        if (!PairStore(context).autoEnabled) return
        AppLog.init(context)
        AppLog.add("BOOT: o celular reiniciou; avisando o usuário para abrir o app.")
        BootReminder.show(top.felipeschwartz.smartwifi.i18n.LanguageStore.wrap(context))
    }
}
