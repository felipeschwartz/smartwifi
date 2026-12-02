package top.felipeschwartz.smartwifi.ui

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
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.delay
import top.felipeschwartz.smartwifi.AppLog
import top.felipeschwartz.smartwifi.service.WifiGuardService
import top.felipeschwartz.smartwifi.wifi.Band
import top.felipeschwartz.smartwifi.wifi.Connection
import top.felipeschwartz.smartwifi.wifi.InternetState
import top.felipeschwartz.smartwifi.wifi.NetworkPair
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

@Composable
fun MainScreen(onBack: () -> Unit = {}, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val store = remember { PairStore(context) }
    val monitor = remember { WifiMonitor(context) }
    val suggestions = remember { SuggestionManager(context) }
    val powerManager = remember { context.getSystemService(Context.POWER_SERVICE) as PowerManager }

    val saved = remember { store.load() }
    var ssid24 by remember { mutableStateOf(saved.ssid24) }
    var pass24 by remember { mutableStateOf(saved.pass24) }
    var ssid5 by remember { mutableStateOf(saved.ssid5) }
    var pass5 by remember { mutableStateOf(saved.pass5) }
    val pair = NetworkPair(ssid24.trim(), pass24, ssid5.trim(), pass5)

    val savedRules = remember { store.loadRules() }
    var leaveText by remember { mutableStateOf(savedRules.leave5Dbm.toString()) }
    var returnText by remember { mutableStateOf(savedRules.return5Dbm.toString()) }
    var holdLeaveText by remember { mutableStateOf((savedRules.holdLeaveMs / 1000).toString()) }
    var holdReturnText by remember { mutableStateOf((savedRules.holdReturnMs / 1000).toString()) }

    fun saveRules() {
        store.saveRules(
            leave5Dbm = leaveText.trim().toIntOrNull() ?: -75,
            return5Dbm = returnText.trim().toIntOrNull() ?: -65,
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
        store.save(pair)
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
            context.startActivity(Intent.createChooser(send, "Compartilhar log"))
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
        TextButton(onClick = onBack) { Text("← Voltar") }
        Text("Smart Wifi — avançado (técnico)", style = MaterialTheme.typography.headlineSmall)

        // --- Permissões ---
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Permissões", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (granted) "Localização, Wi-Fi próximo e notificações: concedidas."
                    else "Faltam permissões (localização e Wi-Fi próximo para ler redes; notificações para o aviso do serviço)."
                )
                if (!granted) {
                    Button(onClick = { permissionLauncher.launch(requiredPermissions()) }) {
                        Text("Conceder permissões")
                    }
                }
            }
        }

        // --- Cadastro do par de redes ---
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Par de redes", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = ssid24, onValueChange = { ssid24 = it },
                    label = { Text("Nome da rede 2,4 GHz (ex.: schwartz)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = pass24, onValueChange = { pass24 = it },
                    label = { Text("Senha 2,4 GHz") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
                OutlinedTextField(
                    value = ssid5, onValueChange = { ssid5 = it },
                    label = { Text("Nome da rede 5 GHz (ex.: schwartz5G)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = pass5, onValueChange = { pass5 = it },
                    label = { Text("Senha 5 GHz") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
                OutlinedButton(onClick = {
                    store.save(pair)
                    addLog("Redes salvas: ${pair.ssid24} / ${pair.ssid5}")
                }) { Text("Salvar redes") }
            }
        }

        // --- Painel ao vivo ---
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Conexão atual (atualiza a cada 2 s)", style = MaterialTheme.typography.titleMedium)
                val c = connection
                if (c == null) {
                    Text("Sem conexão Wi-Fi.")
                } else {
                    Text("Rede: ${c.ssid ?: "(nome indisponível — falta permissão?)"}")
                    Text("Banda: ${c.band.label} (${c.frequencyMhz} MHz)")
                    Text("Sinal (RSSI): ${c.rssiDbm} dBm")
                    Text("Velocidade do link: ${c.linkSpeedMbps} Mbps (tx ${c.txSpeedMbps} / rx ${c.rxSpeedMbps})")
                    Text("BSSID (nó da mesh): ${c.bssid ?: "indisponível"}")
                    Text("Estado da associação: ${c.state}")
                    pair.bandOf(c.ssid)?.let { Text("Pertence ao par cadastrado: ${it.label}") }
                }
                internet?.let {
                    Text("Internet sai pelo: ${it.via}")
                    Text(
                        "Wi-Fi validado pelo Android: " +
                            when (it.wifiValidated) { true -> "sim"; false -> "NÃO"; null -> "sem Wi-Fi" }
                    )
                }
            }
        }

        // --- Varredura ---
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Varredura das redes do par", style = MaterialTheme.typography.titleMedium)
                if (scan.isEmpty()) {
                    Text("Nenhum resultado (cadastre as redes, conceda permissões e varra).")
                } else {
                    scan.forEach {
                        Text("${it.ssid}  ${it.band.label}  ${it.rssiDbm} dBm  ${it.bssid}  (há ${it.ageMs / 1000} s)")
                    }
                }
                OutlinedButton(onClick = {
                    addLog(if (monitor.requestScan()) "Varredura pedida." else "Varredura negada/limitada pelo sistema.")
                }) { Text("Varrer agora") }
            }
        }

        // --- Sugestões / prioridade (ferramentas de teste) ---
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Sugestões e prioridade (teste manual)", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Envia as duas redes ao sistema e dá prioridade máxima à escolhida. " +
                        "O Android decide se e quando troca; observe o painel e o log."
                )
                Button(onClick = {
                    store.save(pair)
                    val r = suggestions.apply(pair, Band.GHZ_24)
                    addLog("Prioridade 2,4 GHz: ${r.message}")
                }) { Text("Priorizar 2,4 GHz") }
                Button(onClick = {
                    store.save(pair)
                    val r = suggestions.apply(pair, Band.GHZ_5)
                    addLog("Prioridade 5 GHz: ${r.message}")
                }) { Text("Priorizar 5 GHz") }
                OutlinedButton(onClick = {
                    addLog("Remover sugestões: ${suggestions.removeAll().message}")
                }) { Text("Remover sugestões") }
                OutlinedButton(onClick = {
                    suggestions.listCurrent().forEach { addLog(it) }
                }) { Text("Ver sugestões do sistema") }
            }
        }

        // --- Automação (serviço em segundo plano) ---
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Automação em segundo plano", style = MaterialTheme.typography.titleMedium)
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
                    Text(if (autoOn) "Ligada" else "Desligada")
                }
                Text(
                    if (serviceRunning) "Serviço em execução (age só com a tela ligada)."
                    else "Serviço parado.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = leaveText, onValueChange = { leaveText = it; saveRules() },
                    label = { Text("Sair do 5 GHz abaixo de (dBm)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = returnText, onValueChange = { returnText = it; saveRules() },
                    label = { Text("Voltar ao 5 GHz a partir de (dBm)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = holdLeaveText, onValueChange = { holdLeaveText = it; saveRules() },
                    label = { Text("Espera para sair do 5 GHz fraco (segundos)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = holdReturnText, onValueChange = { holdReturnText = it; saveRules() },
                    label = { Text("Espera para voltar ao 5 GHz bom (segundos)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "As esperas contam a partir de quando a tela liga. Valores baixos decidem mais rápido, " +
                        "mas reagem a oscilações curtas do sinal. Mínimo de 60 s entre trocas; " +
                        "cada troca causa uma queda de 4 a 5 s. A volta ao 5 GHz ainda precisa de uma " +
                        "varredura (3 a 5 s).",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    if (batteryExempt) "Bateria: app isento da otimização (ok)."
                    else "Bateria: o app NÃO está isento. A Samsung pode suspender o serviço.",
                )
                if (!batteryExempt) {
                    OutlinedButton(onClick = { requestBatteryExemption() }) {
                        Text("Isentar da otimização de bateria")
                    }
                }
            }
        }

        // --- Log ---
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Log (mais recente primeiro)", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Também é gravado em arquivo (até ~1 MB) e sobrevive se o Android encerrar o app.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { shareLog() }) { Text("Compartilhar log") }
                    OutlinedButton(onClick = { AppLog.clear() }) { Text("Limpar log") }
                }
                if (AppLog.lines.isEmpty()) Text("Vazio.")
                AppLog.lines.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}
