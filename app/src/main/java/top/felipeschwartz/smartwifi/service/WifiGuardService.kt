package top.felipeschwartz.smartwifi.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import top.felipeschwartz.smartwifi.R
import top.felipeschwartz.smartwifi.rules.ServiceKill
import top.felipeschwartz.smartwifi.ui.localized
import top.felipeschwartz.smartwifi.AppLog
import top.felipeschwartz.smartwifi.MainActivity
import top.felipeschwartz.smartwifi.rules.Decider
import top.felipeschwartz.smartwifi.rules.Decision
import top.felipeschwartz.smartwifi.rules.Sample
import top.felipeschwartz.smartwifi.wifi.Band
import top.felipeschwartz.smartwifi.wifi.PairStore
import top.felipeschwartz.smartwifi.wifi.SuggestionManager
import top.felipeschwartz.smartwifi.wifi.WifiMonitor

/**
 * Serviço em primeiro plano que roda a regra automática enquanto a TELA ESTÁ LIGADA.
 * Com a tela apagada ele fica em espera (sem varrer, sem decidir).
 *
 * Fica em primeiro plano (notificação fixa) porque o aviso de "tela ligou/apagou" só chega a
 * um app que já está rodando, e para o Android não encerrá-lo.
 */
class WifiGuardService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var store: PairStore
    private lateinit var monitor: WifiMonitor
    private lateinit var suggestions: SuggestionManager
    private val decider = Decider()

    private var looping = false
    private var lastScanMs = 0L
    private var lastNotifText = ""
    private var lastNotifMs = 0L
    private var receiversRegistered = false
    private var networkCallbacksRegistered = false
    private var lastWifiKey: String? = null
    private var lastDefaultVia: String? = null

    // Conferência da troca pedida: sem o EVENTO de conexão por sugestão, o Android provavelmente
    // está usando uma rede salva com o mesmo nome (o app não pode esquecê-la).
    private var pendingTarget: Band? = null
    private var pendingSinceMs = 0L      // quando a troca foi pedida (para comparar com o EVENTO)
    private var pendingCheckFromMs = 0L  // de quando contar a espera: reinicia a cada vez que a tela liga
    private var lastEventMs = 0L

    /**
     * O Android avisa sempre que o Wi-Fi conecta, muda de rede/banda/nó ou perde a validação da
     * internet, inclusive com a tela apagada. Não faz varredura nem consulta periódica.
     */
    private val wifiCallback = object : ConnectivityManager.NetworkCallback(
        ConnectivityManager.NetworkCallback.FLAG_INCLUDE_LOCATION_INFO
    ) {
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            val info = caps.transportInfo as? WifiInfo ?: return
            val ssid = info.ssid?.removeSurrounding("\"")?.takeIf { it != WifiManager.UNKNOWN_SSID }
            val band = Band.fromFrequency(info.frequency)
            // O Android entrega também uma cópia do mesmo evento com o endereço zerado: ignora.
            if (info.bssid == "00:00:00:00:00:00") return
            val validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            // O sinal muda toda hora; só registra quando rede, banda, nó ou validação mudam.
            val key = "$ssid|$band|${info.bssid}|$validated"
            if (key == lastWifiKey) return
            lastWifiKey = key
            AppLog.add(
                "REDE: ${ssid ?: "(nome oculto)"} em ${band.label}, ${info.rssi} dBm, " +
                    "bssid ${info.bssid ?: "?"}, link ${info.linkSpeed} Mbps, " +
                    "internet ${if (validated) "validada" else "NÃO validada"}"
            )
        }

        override fun onLost(network: Network) {
            lastWifiKey = null
            AppLog.add("REDE: Wi-Fi desconectado.")
        }
    }

    /** Avisa por onde a internet passou a sair (Wi-Fi ou dados móveis). */
    private val defaultCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            val via = when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "dados móveis"
                else -> "outra rede"
            }
            if (via == lastDefaultVia) return
            lastDefaultVia = via
            AppLog.add("INTERNET: agora sai pelo $via.")
        }

        override fun onLost(network: Network) {
            lastDefaultVia = null
            AppLog.add("INTERNET: sem rede padrão.")
        }
    }

    private val tickRunnable = object : Runnable {
        override fun run() {
            if (!looping) return
            try {
                tick()
            } catch (e: Exception) {
                AppLog.add("AUTO: erro no serviço: ${e.message}")
            }
            handler.postDelayed(this, TICK_MS)
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_ON -> startLoop("tela ligou")
                Intent.ACTION_SCREEN_OFF -> stopLoop("tela apagou")
            }
        }
    }

    private val suggestionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            lastEventMs = SystemClock.elapsedRealtime()
            AppLog.add("EVENTO: o sistema conectou usando uma sugestão deste app.")
            if (store.savedNetworkSuspected) {
                store.savedNetworkSuspected = false
                AppLog.add("AUTO: as sugestões voltaram a ser usadas; aviso de rede salva removido.")
            }
        }
    }

    /** Aplica o idioma escolhido no app aos textos da notificação. */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(top.felipeschwartz.smartwifi.i18n.LanguageStore.wrap(newBase))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        AppLog.init(this)
        store = PairStore(this)
        monitor = WifiMonitor(this)
        suggestions = SuggestionManager(this)
        createChannel()
        try {
            startForeground(
                NOTIF_ID,
                buildNotification(getString(R.string.notif_starting)),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            )
        } catch (e: Exception) {
            AppLog.add("AUTO: o Android não deixou o serviço iniciar: ${e.message}")
            stopSelf()
            return
        }
        running = true
        BootReminder.cancel(this)

        // O serviço anterior morreu sem o app pedir? (ver ServiceKill)
        val bootMs = System.currentTimeMillis() - SystemClock.elapsedRealtime()
        if (ServiceKill.wasKilled(store.serviceAlive, store.serviceBootMs, bootMs)) {
            store.killCount = store.killCount + 1
            store.lastKillMs = System.currentTimeMillis()
            AppLog.add("AVISO: o Android encerrou o serviço sem o app pedir (${store.killCount}ª vez).")
        }
        store.serviceBootMs = bootMs
        store.serviceAlive = true

        ContextCompat.registerReceiver(
            this,
            screenReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        ContextCompat.registerReceiver(
            this,
            suggestionReceiver,
            IntentFilter(WifiManager.ACTION_WIFI_NETWORK_SUGGESTION_POST_CONNECTION),
            ContextCompat.RECEIVER_EXPORTED,
        )
        receiversRegistered = true
        registerNetworkCallbacks()

        AppLog.add("AUTO: serviço iniciado.")
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (pm.isInteractive) startLoop("serviço iniciado com a tela ligada")
        else updateNotification(getString(R.string.notif_standby))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        running = false
        looping = false
        handler.removeCallbacks(tickRunnable)
        unregisterNetworkCallbacks()
        if (receiversRegistered) {
            try {
                unregisterReceiver(screenReceiver)
                unregisterReceiver(suggestionReceiver)
            } catch (e: IllegalArgumentException) {
                // já removidos
            }
            receiversRegistered = false
            AppLog.add("AUTO: serviço parado.")
        }
        super.onDestroy()
    }

    private fun startLoop(reason: String) {
        if (looping) return
        looping = true
        // A espera recomeça do zero: não vale contar o tempo em que a tela estava apagada.
        decider.reset()
        lastScanMs = 0L
        // O Android costuma demorar para reconectar com a tela apagada: a espera da conferência
        // da troca pedida só conta com a tela ligada.
        if (pendingTarget != null) pendingCheckFromMs = SystemClock.elapsedRealtime()
        AppLog.add("AUTO: ativo ($reason).")
        handler.post(tickRunnable)
    }

    private fun stopLoop(reason: String) {
        if (!looping) return
        looping = false
        handler.removeCallbacks(tickRunnable)
        AppLog.add("AUTO: em espera ($reason).")
        updateNotification(getString(R.string.notif_standby), force = true)
    }

    private fun tick() {
        val pair = store.load()
        if (!pair.isComplete) {
            updateNotification(getString(R.string.notif_setup))
            return
        }
        val rules = store.loadRules()
        val now = monitor.current()
        val entries = monitor.scanFor(setOf(pair.ssid24, pair.ssid5))
        val nowMs = SystemClock.elapsedRealtime()

        // Pede varredura a cada 30 s (o Android limita a frequência).
        if (nowMs - lastScanMs >= SCAN_EVERY_MS) {
            monitor.requestScan()
            lastScanMs = nowMs
        }

        val stable = now != null && now.state == "COMPLETED" && now.rssiDbm > -127
        val band = if (stable) pair.bandOf(now?.ssid) else null
        val best5 = entries
            .filter { it.ssid == pair.ssid5 && it.ageMs < 60_000 }
            .maxOfOrNull { it.rssiDbm }

        // Melhor sinal recente do 2,4 GHz do par: o decisor só tira o celular do 5 GHz se ele estiver
        // disponível (senão o celular ficaria sem Wi-Fi).
        val best24 = entries
            .filter { it.ssid == pair.ssid24 && it.ageMs < 60_000 }
            .maxOfOrNull { it.rssiDbm }

        val outcome = decider.evaluate(Sample(nowMs, band, now?.rssiDbm, best5, best24), rules)
        if (outcome.decision == Decision.STAY_5) {
            AppLog.add("AUTO: ${outcome.reason}.")
        } else if (outcome.decision != Decision.NONE) {
            val target = if (outcome.decision == Decision.GO_24) Band.GHZ_24 else Band.GHZ_5
            AppLog.add("AUTO: ${outcome.reason}")
            AppLog.add("AUTO: ${suggestions.apply(pair, target).message}")
            decider.onSwitched(nowMs)
            pendingTarget = target
            pendingSinceMs = nowMs
            pendingCheckFromMs = nowMs
            val hora = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))
            store.lastSwitch =
                if (target == Band.GHZ_24) "passou para o 2,4 GHz às $hora"
                else "voltou para o 5 GHz às $hora"
        }

        // A troca pedida foi feita por uma sugestão do app? (o EVENTO chega em poucos segundos)
        // Só se conclui algo quando o celular está conectado a uma rede do par: sem Wi-Fi (fora
        // de alcance, sinal fraco ou tela apagada) não dá para saber, e continua esperando.
        val pending = pendingTarget
        if (pending != null) {
            if (lastEventMs >= pendingSinceMs) {
                pendingTarget = null
            } else if (band != null && nowMs - pendingCheckFromMs >= CHECK_AFTER_MS) {
                pendingTarget = null
                store.savedNetworkSuspected = true
                AppLog.add(
                    "AVISO: pedi a troca para ${pending.label} há ${(nowMs - pendingSinceMs) / 1000} s e o " +
                        "celular está conectado a ${now?.ssid}, mas o Android não usou uma sugestão do app. " +
                        "Provável rede salva com o mesmo nome: esqueça-a nas configurações do Wi-Fi."
                )
            }
        }

        val status = if (now == null) getString(R.string.notif_no_wifi)
        else getString(R.string.notif_status, now.ssid ?: "?", now.band.localized(this), now.rssiDbm)
        updateNotification(status)
    }

    private fun registerNetworkCallbacks() {
        try {
            val cm = getSystemService(ConnectivityManager::class.java)
            cm.registerNetworkCallback(
                NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(),
                wifiCallback,
            )
            cm.registerDefaultNetworkCallback(defaultCallback)
            networkCallbacksRegistered = true
        } catch (e: Exception) {
            AppLog.add("AUTO: não consegui acompanhar a rede em segundo plano: ${e.message}")
        }
    }

    private fun unregisterNetworkCallbacks() {
        if (!networkCallbacksRegistered) return
        try {
            val cm = getSystemService(ConnectivityManager::class.java)
            cm.unregisterNetworkCallback(wifiCallback)
            cm.unregisterNetworkCallback(defaultCallback)
        } catch (e: Exception) {
            // já removidos
        }
        networkCallbacksRegistered = false
    }

    // --- Notificação ---

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID, getString(R.string.notif_channel), NotificationManager.IMPORTANCE_LOW,
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun buildNotification(text: String): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_wifi)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .build()
    }

    /** Atualiza o texto da notificação, no máximo a cada 10 s (a menos que [force]). */
    private fun updateNotification(text: String, force: Boolean = false) {
        val nowMs = SystemClock.elapsedRealtime()
        if (text == lastNotifText) return
        if (!force && nowMs - lastNotifMs < 10_000) return
        lastNotifText = text
        lastNotifMs = nowMs
        getSystemService(NotificationManager::class.java).notify(NOTIF_ID, buildNotification(text))
    }

    companion object {
        /** Verdadeiro enquanto o serviço está rodando (lido pela tela). */
        @Volatile
        var running = false

        private const val CHANNEL_ID = "smartwifi_guard"
        private const val NOTIF_ID = 1
        private const val TICK_MS = 2_000L
        private const val SCAN_EVERY_MS = 30_000L
        private const val CHECK_AFTER_MS = 30_000L
    }
}
