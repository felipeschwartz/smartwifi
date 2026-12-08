package top.felipeschwartz.smartwifi.ui

import android.annotation.SuppressLint
import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.delay
import top.felipeschwartz.smartwifi.AppLog
import top.felipeschwartz.smartwifi.R
import top.felipeschwartz.smartwifi.service.WifiGuardService
import top.felipeschwartz.smartwifi.wifi.Band
import top.felipeschwartz.smartwifi.wifi.Connection
import top.felipeschwartz.smartwifi.wifi.InternetState
import top.felipeschwartz.smartwifi.wifi.PairStore
import top.felipeschwartz.smartwifi.wifi.ScanEntry
import top.felipeschwartz.smartwifi.wifi.SuggestionManager
import top.felipeschwartz.smartwifi.wifi.WifiMonitor

internal fun requiredPermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= 33) {
        arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.NEARBY_WIFI_DEVICES,
            Manifest.permission.POST_NOTIFICATIONS,
        )
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

/** Verdadeiro se todas as permissões necessárias estão concedidas. */
internal fun hasAllPermissions(context: Context): Boolean = requiredPermissions().all {
    ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
}

// Os textos são lidos dentro de ações (toques), e trocar o idioma recria a tela: não há texto velho.
@SuppressLint("LocalContextGetResourceValueCall")
@Composable
fun MainScreen(
    onBack: () -> Unit = {},
    onOpenSetup: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val store = remember { PairStore(context) }
    val monitor = remember { WifiMonitor(context) }
    val suggestions = remember { SuggestionManager(context) }
    val powerManager = remember { context.getSystemService(Context.POWER_SERVICE) as PowerManager }

    // As redes vêm do armazenamento e só são lidas aqui (as senhas ficam em memória e nunca são
    // mostradas). Para mudar nome ou senha, o usuário usa a tela Redes.
    var pair by remember { mutableStateOf(store.load()) }

    val savedRules = remember { store.loadRules() }
    var leaveText by remember { mutableStateOf(savedRules.leave5Dbm.toString()) }
    var returnText by remember { mutableStateOf(savedRules.return5Dbm.toString()) }
    var min24Text by remember { mutableStateOf(savedRules.min24ToLeaveDbm.toString()) }
    var holdLeaveText by remember { mutableStateOf((savedRules.holdLeaveMs / 1000).toString()) }
    var holdReturnText by remember { mutableStateOf((savedRules.holdReturnMs / 1000).toString()) }

    fun saveRules() {
        store.saveRules(
            leave5Dbm = leaveText.trim().toIntOrNull() ?: -75,
            return5Dbm = returnText.trim().toIntOrNull() ?: -65,
            min24ToLeaveDbm = min24Text.trim().toIntOrNull() ?: -80,
            holdLeaveS = (holdLeaveText.trim().toIntOrNull() ?: PairStore.DEFAULT_HOLD_LEAVE_S).coerceIn(0, 120),
            holdReturnS = (holdReturnText.trim().toIntOrNull() ?: PairStore.DEFAULT_HOLD_RETURN_S).coerceIn(0, 120),
        )
    }

    fun hasPermissions() = requiredPermissions().all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    fun isBatteryExempt() = powerManager.isIgnoringBatteryOptimizations(context.packageName)

    var granted by remember { mutableStateOf(hasPermissions()) }
    var connection by remember { mutableStateOf<Connection?>(null) }
    var scan by remember { mutableStateOf<List<ScanEntry>>(emptyList()) }
    var internet by remember { mutableStateOf<InternetState?>(null) }
    var autoOn by remember { mutableStateOf(store.autoEnabled) }
    var serviceRunning by remember { mutableStateOf(WifiGuardService.running) }
    var batteryExempt by remember { mutableStateOf(isBatteryExempt()) }

    fun addLog(msg: String) = AppLog.add(msg)

    fun startGuard() {
        saveRules()
        ContextCompat.startForegroundService(context, Intent(context, WifiGuardService::class.java))
    }

    fun stopGuard() {
        context.stopService(Intent(context, WifiGuardService::class.java))
    }

    fun requestBatteryExemption() {
        try {
            context.startActivity(
                Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:${context.packageName}"),
                )
            )
        } catch (e: Exception) {
            try {
                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } catch (e2: Exception) {
                addLog("Não consegui abrir as configurações de bateria: ${e2.message}")
            }
        }
    }

    fun shareLog() {
        val file = AppLog.exportFile()
        if (file == null || file.length() == 0L) {
            addLog("Log vazio ou indisponível para compartilhar.")
            return
        }
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Smart Wifi - log")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(send, context.getString(R.string.adv_share_log)))
        } catch (e: Exception) {
            addLog("Não consegui compartilhar o log: ${e.message}")
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        granted = hasPermissions()
        addLog(if (granted) "Permissões concedidas." else "Permissões negadas.")
    }

    val currentPair by rememberUpdatedState(pair)

    // O sistema avisa o app quando se conecta a uma rede que veio das suas sugestões.
    // Com o serviço rodando, é ele quem registra o evento (para não duplicar no log).
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                if (!WifiGuardService.running) {
                    addLog("EVENTO: o sistema conectou usando uma sugestão deste app.")
                }
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(WifiManager.ACTION_WIFI_NETWORK_SUGGESTION_POST_CONNECTION),
            ContextCompat.RECEIVER_EXPORTED,
        )
        onDispose { context.unregisterReceiver(receiver) }
    }

    // Atualiza o painel a cada 2 s e registra no log quando a rede ou a banda muda.
    // (A decisão de trocar de banda é do serviço, não daqui.)
    LaunchedEffect(Unit) {
        var lastKey: String? = null
        var lastNetKey: String? = null
        while (true) {
            pair = store.load()
            granted = hasPermissions()
            serviceRunning = WifiGuardService.running
            batteryExempt = isBatteryExempt()
            val now = monitor.current()
            connection = now
            val net = monitor.internet()
            internet = net
            val netKey = "${net.via}|${net.wifiValidated}"
            if (netKey != lastNetKey) {
                val wifiText = when (net.wifiValidated) {
                    true -> "Wi-Fi com internet validada pelo Android"
                    false -> "Wi-Fi SEM internet validada pelo Android"
                    null -> "sem Wi-Fi conectado"
                }
                if (!WifiGuardService.running) addLog("INTERNET: sai pelo ${net.via}; $wifiText.")
                lastNetKey = netKey
            }
            scan = monitor.scanFor(
                setOf(currentPair.ssid24, currentPair.ssid5).filter { it.isNotBlank() }.toSet()
            )
            val key = now?.let { "${it.ssid}|${it.band}|${it.bssid}|${it.state}" } ?: "desconectado"
            if (key != lastKey) {
                // Com o serviço rodando, é ele quem registra as mudanças de rede (linhas REDE:).
                if (!WifiGuardService.running) addLog(
                    if (now == null) "Desconectado do Wi-Fi."
                    else "Conectado a ${now.ssid ?: "(nome oculto)"} em ${now.band.label}, " +
                        "${now.rssiDbm} dBm, bssid ${now.bssid ?: "?"}, estado ${now.state}, link ${now.linkSpeedMbps} Mbps"
                )
                lastKey = key
            }
            delay(2000)
        }
    }

    Column(
        modifier = modifier
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = onBack) { Text(stringResource(R.string.adv_back)) }
        Text(stringResource(R.string.adv_title), style = MaterialTheme.typography.headlineSmall)

        // --- Permissões ---
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.adv_perm_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(if (granted) R.string.adv_perm_ok else R.string.adv_perm_missing)
                )
                if (!granted) {
                    Button(onClick = { permissionLauncher.launch(requiredPermissions()) }) {
                        Text(stringResource(R.string.perm_grant))
                    }
                }
            }
        }

        // --- Redes (só leitura; a edição fica na tela Redes) ---
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.adv_networks), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.adv_net_line_24, pair.ssid24.ifBlank { stringResource(R.string.adv_not_configured) }))
                Text(stringResource(R.string.adv_net_line_5, pair.ssid5.ifBlank { stringResource(R.string.adv_not_configured) }))
                Text(
                    stringResource(if (pair.isComplete) R.string.adv_pass_hidden else R.string.adv_pass_missing),
                )
                Text(
                    stringResource(R.string.adv_networks_hint),
                    style = MaterialTheme.typography.bodySmall,
                )
                Button(onClick = onOpenSetup) { Text(stringResource(R.string.adv_open_networks)) }
            }
        }

        // --- Painel ao vivo ---
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.adv_current_title), style = MaterialTheme.typography.titleMedium)
                val c = connection
                if (c == null) {
                    Text(stringResource(R.string.adv_no_wifi))
                } else {
                    Text(stringResource(R.string.adv_network, c.ssid ?: stringResource(R.string.adv_name_unavailable)))
                    Text(stringResource(R.string.adv_band, c.band.localized(), c.frequencyMhz))
                    Text(stringResource(R.string.adv_rssi, c.rssiDbm))
                    Text(stringResource(R.string.adv_link, c.linkSpeedMbps, c.txSpeedMbps, c.rxSpeedMbps))
                    Text(stringResource(R.string.adv_bssid, c.bssid ?: stringResource(R.string.card_unavailable)))
                    Text(stringResource(R.string.adv_state, c.state))
                    pair.bandOf(c.ssid)?.let { Text(stringResource(R.string.adv_in_pair, it.localized())) }
                }
                internet?.let {
                    Text(stringResource(R.string.adv_internet_via, viaText(it.via)))
                    Text(
                        stringResource(
                            R.string.adv_validated,
                            stringResource(
                                when (it.wifiValidated) {
                                    true -> R.string.adv_yes
                                    false -> R.string.adv_no
                                    null -> R.string.adv_no_wifi_short
                                }
                            )
                        )
                    )
                }
            }
        }

        // --- Varredura ---
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.adv_scan_title), style = MaterialTheme.typography.titleMedium)
                if (scan.isEmpty()) {
                    Text(stringResource(R.string.adv_scan_empty))
                } else {
                    scan.forEach {
                        Text(stringResource(R.string.adv_scan_line, it.ssid, it.band.localized(), it.rssiDbm, it.bssid, (it.ageMs / 1000).toInt()))
                    }
                }
                OutlinedButton(onClick = {
                    addLog(if (monitor.requestScan()) "Varredura pedida." else "Varredura negada/limitada pelo sistema.")
                }) { Text(stringResource(R.string.adv_scan_now)) }
            }
        }

        // --- Sugestões / prioridade (ferramentas de teste) ---
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.adv_test_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.adv_test_desc)
                )
                Button(onClick = {
                    val r = suggestions.apply(pair, Band.GHZ_24)
                    addLog("Prioridade 2,4 GHz: ${r.message}")
                }) { Text(stringResource(R.string.adv_prefer_24)) }
                Button(onClick = {
                    val r = suggestions.apply(pair, Band.GHZ_5)
                    addLog("Prioridade 5 GHz: ${r.message}")
                }) { Text(stringResource(R.string.adv_prefer_5)) }
                OutlinedButton(onClick = {
                    addLog("Remover sugestões: ${suggestions.removeAll().message}")
                }) { Text(stringResource(R.string.adv_remove_sugg)) }
                OutlinedButton(onClick = {
                    suggestions.listCurrent().forEach { addLog(it) }
                }) { Text(stringResource(R.string.adv_list_sugg)) }
            }
        }

        // --- Automação (serviço em segundo plano) ---
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.adv_auto_title), style = MaterialTheme.typography.titleMedium)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Switch(checked = autoOn, onCheckedChange = { on ->
                        if (on) {
                            if (!granted) {
                                addLog("AUTO: conceda as permissões antes de ligar.")
                            } else if (!pair.isComplete) {
                                addLog("AUTO: preencha os nomes das duas redes (diferentes entre si) antes de ligar.")
                            } else {
                                autoOn = true
                                store.autoEnabled = true
                                startGuard()
                                addLog(
                                    "AUTO: ligada (sai do 5 GHz abaixo de ${store.loadRules().leave5Dbm} dBm " +
                                        "após ${store.loadRules().holdLeaveMs / 1000} s; volta a partir de " +
                                        "${store.loadRules().return5Dbm} dBm após ${store.loadRules().holdReturnMs / 1000} s)."
                                )
                            }
                        } else {
                            autoOn = false
                            store.autoEnabled = false
                            stopGuard()
                            addLog("AUTO: desligada.")
                        }
                    })
                    Text(stringResource(if (autoOn) R.string.adv_on else R.string.adv_off))
                }
                Text(
                    stringResource(if (serviceRunning) R.string.adv_service_running else R.string.adv_service_stopped),
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = leaveText, onValueChange = { leaveText = it; saveRules() },
                    label = { Text(stringResource(R.string.adv_f_leave)) },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = returnText, onValueChange = { returnText = it; saveRules() },
                    label = { Text(stringResource(R.string.adv_f_return)) },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = min24Text, onValueChange = { min24Text = it; saveRules() },
                    label = { Text(stringResource(R.string.adv_f_min24)) },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = holdLeaveText, onValueChange = { holdLeaveText = it; saveRules() },
                    label = { Text(stringResource(R.string.adv_f_hold_leave)) },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = holdReturnText, onValueChange = { holdReturnText = it; saveRules() },
                    label = { Text(stringResource(R.string.adv_f_hold_return)) },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    stringResource(R.string.adv_holds_note),
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    stringResource(if (batteryExempt) R.string.adv_battery_ok else R.string.adv_battery_bad),
                )
                if (!batteryExempt) {
                    OutlinedButton(onClick = { requestBatteryExemption() }) {
                        Text(stringResource(R.string.adv_battery_button))
                    }
                }
            }
        }

        // --- Log ---
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.adv_log_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.adv_log_note),
                    style = MaterialTheme.typography.bodySmall,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { shareLog() }) { Text(stringResource(R.string.adv_share_log)) }
                    OutlinedButton(onClick = { AppLog.clear() }) { Text(stringResource(R.string.adv_clear_log)) }
                }
                if (AppLog.lines.isEmpty()) Text(stringResource(R.string.adv_log_empty))
                AppLog.lines.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}
