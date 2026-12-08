package top.felipeschwartz.smartwifi.ui

import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import top.felipeschwartz.smartwifi.R
import top.felipeschwartz.smartwifi.rules.Rules
import top.felipeschwartz.smartwifi.service.WifiGuardService
import top.felipeschwartz.smartwifi.wifi.Band
import top.felipeschwartz.smartwifi.wifi.Connection
import top.felipeschwartz.smartwifi.wifi.InternetState
import top.felipeschwartz.smartwifi.wifi.PairStore
import top.felipeschwartz.smartwifi.wifi.ScanEntry
import top.felipeschwartz.smartwifi.wifi.WifiMonitor

/**
 * Painel: a rede conectada em destaque e, abaixo, um cartão para cada rede do par.
 * A cor do cartão segue o sinal: verde (bom), amarelo (razoável), vermelho (ruim; no 5 GHz é
 * o ponto em que o app passa para o 2,4 GHz).
 */
@Composable
fun HomeScreen(
    onOpenSetup: () -> Unit,
    onOpenAutomation: () -> Unit,
    onOpenAdvanced: () -> Unit,
    onOpenLanguage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val store = remember { PairStore(context) }
    val monitor = remember { WifiMonitor(context) }

    var pair by remember { mutableStateOf(store.load()) }
    var rules by remember { mutableStateOf(store.loadRules()) }
    var connection by remember { mutableStateOf<Connection?>(null) }
    var internet by remember { mutableStateOf<InternetState?>(null) }
    var scan by remember { mutableStateOf<List<ScanEntry>>(emptyList()) }
    var granted by remember { mutableStateOf(hasAllPermissions(context)) }
    var autoOn by remember { mutableStateOf(store.autoEnabled) }
    var serviceRunning by remember { mutableStateOf(WifiGuardService.running) }
    var lastSwitch by remember { mutableStateOf(store.lastSwitch) }
    var suspected by remember { mutableStateOf(store.savedNetworkSuspected) }
    var killMs by remember { mutableStateOf(store.lastKillMs) }
    var killDismissedMs by remember { mutableStateOf(store.killNoticeDismissedMs) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        granted = hasAllPermissions(context)
        if (granted) applyInitialPreference(context)
    }

    // Atualiza a cada 2 s enquanto o painel está aberto.
    LaunchedEffect(Unit) {
        var lastScanMs = 0L
        while (true) {
            pair = store.load()
            rules = store.loadRules()
            granted = hasAllPermissions(context)
            autoOn = store.autoEnabled
            serviceRunning = WifiGuardService.running
            lastSwitch = store.lastSwitch
            suspected = store.savedNetworkSuspected
            killMs = store.lastKillMs
            killDismissedMs = store.killNoticeDismissedMs
            connection = monitor.current()
            internet = monitor.internet()
            scan = monitor.scanFor(
                setOf(pair.ssid24, pair.ssid5).filter { it.isNotBlank() }.toSet()
            )
            // Com o serviço rodando, é ele quem pede as varreduras (o Android limita a frequência).
            val nowMs = SystemClock.elapsedRealtime()
            if (!WifiGuardService.running && granted && pair.isComplete && nowMs - lastScanMs >= 30_000) {
                monitor.requestScan()
                lastScanMs = nowMs
            }
            delay(2000)
        }
    }

    val c = connection
    val net = internet
    val inPair = pair.bandOf(c?.ssid)

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Smart Wifi", style = MaterialTheme.typography.headlineMedium)

        if (!granted) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.home_missing_perms), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.home_missing_perms_text),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Button(onClick = { permissionLauncher.launch(requiredPermissions()) }) {
                        Text(stringResource(R.string.perm_grant))
                    }
                }
            }
        }

        if (!pair.isComplete) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.home_setup_needed), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.home_setup_needed_text),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Button(onClick = onOpenSetup) { Text(stringResource(R.string.home_setup_button)) }
                }
            }
        }

        // --- Aviso: o Android não usou a troca pedida (provável rede salva com o mesmo nome) ---
        if (suspected && pair.isComplete) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(R.string.home_saved_warning_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Text(
                        stringResource(R.string.home_saved_warning_text, pair.ssid24, pair.ssid5),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { openWifiSettings(context) }) { Text(stringResource(R.string.home_open_wifi)) }
                        OutlinedButton(onClick = {
                            store.savedNetworkSuspected = false
                            store.savedNetworksForgotten = true
                            suspected = false
                        }) { Text(stringResource(R.string.home_already_forgot)) }
                    }
                }
            }
        }

        // --- Aviso: o Android encerrou o serviço (mostra por 14 dias, até o usuário dispensar) ---
        val recentKill = killMs > killDismissedMs && System.currentTimeMillis() - killMs < 14L * 24 * 3600 * 1000
        if (recentKill && pair.isComplete) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(R.string.home_killed_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Text(
                        stringResource(R.string.home_killed_text, store.killCount),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { openAppSettings(context) }) {
                            Text(stringResource(R.string.home_killed_open))
                        }
                        OutlinedButton(onClick = {
                            store.killNoticeDismissedMs = killMs
                            killDismissedMs = killMs
                        }) { Text(stringResource(R.string.home_killed_ok)) }
                    }
                }
            }
        }

        // --- Conectado fora do par (ou sem Wi-Fi) ---
        if (c == null || inPair == null) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.home_connected_network), style = MaterialTheme.typography.labelLarge)
                    if (c == null) {
                        Text(stringResource(R.string.home_no_wifi), style = MaterialTheme.typography.headlineSmall)
                        Text(
                            stringResource(if (net?.via == "dados móveis") R.string.home_using_mobile else R.string.home_no_internet),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    } else {
                        Text(c.ssid ?: stringResource(R.string.home_hidden_name), style = MaterialTheme.typography.headlineSmall)
                        Text("${c.band.localized()} • ${c.rssiDbm} dBm", style = MaterialTheme.typography.titleMedium)
                        Text(
                            stringResource(R.string.home_outside_pair),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }

        // --- O par de redes ---
        if (pair.isComplete) {
            Text(stringResource(R.string.home_your_networks), style = MaterialTheme.typography.titleMedium)
            NetworkCard(Band.GHZ_5, pair.ssid5, connection, scan, rules, net)
            NetworkCard(Band.GHZ_24, pair.ssid24, connection, scan, rules, net)
            Text(
                stringResource(R.string.home_legend),
                style = MaterialTheme.typography.bodySmall,
            )
        }

        // --- Sugestões do analisador (só aparece se houver algo) ---
        SuggestionsSection(store)

        // --- Estado da automação ---
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    stringResource(if (autoOn) R.string.home_auto_on else R.string.home_auto_off),
                    style = MaterialTheme.typography.titleMedium,
                )
                if (autoOn && !serviceRunning) {
                    Text(
                        stringResource(R.string.home_service_stopped),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (lastSwitch.isNotBlank()) {
                    Text(stringResource(R.string.home_last_switch, lastSwitch), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        OutlinedButton(onClick = onOpenAutomation, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.home_btn_automation))
        }
        OutlinedButton(onClick = onOpenSetup, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.home_btn_networks))
        }
        OutlinedButton(onClick = onOpenAdvanced, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.home_btn_advanced))
        }
        OutlinedButton(onClick = onOpenLanguage, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.language_button))
        }
    }
}

@Composable
private fun NetworkCard(
    band: Band,
    ssid: String,
    connection: Connection?,
    scan: List<ScanEntry>,
    rules: Rules,
    net: InternetState?,
) {
    val current = connection?.ssid == ssid
    val seen = scan.filter { it.ssid == ssid && it.ageMs < 120_000 }.maxByOrNull { it.rssiDbm }
    val rssi: Int? = if (current) connection?.rssiDbm else seen?.rssiDbm
    val quality = rssi?.let { signalQuality(band, it, rules) }

    Card(Modifier.fillMaxWidth(), colors = qualityCardColors(quality)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                if (current) stringResource(R.string.card_connected_now, band.localized()) else band.localized(),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(ssid, style = MaterialTheme.typography.headlineSmall)
            if (rssi == null || quality == null) {
                Text(
                    stringResource(R.string.card_not_detected),
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                Text(
                    stringResource(R.string.card_signal, rssi, qualityText(quality).lowercase()),
                    style = MaterialTheme.typography.titleMedium,
                )
                if (!current && seen != null) {
                    Text(stringResource(R.string.card_seen_ago, (seen.ageMs / 1000).toInt()), style = MaterialTheme.typography.bodySmall)
                }
                if (band == Band.GHZ_5 && quality == Quality.BAD) {
                    Text(
                        stringResource(R.string.card_below_leave, rules.leave5Dbm),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            // Detalhes só no cartão da rede em que o celular está conectado.
            if (current && connection != null) {
                Text(
                    stringResource(R.string.card_link_speed, connection.linkSpeedMbps),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    stringResource(R.string.card_access_point, connection.bssid ?: stringResource(R.string.card_unavailable)),
                    style = MaterialTheme.typography.bodySmall,
                )
                net?.let {
                    val via = stringResource(
                        if (it.via == "dados móveis") R.string.card_internet_mobile else R.string.card_internet_wifi
                    )
                    val valid = when (it.wifiValidated) {
                        true -> " • " + stringResource(R.string.card_validated)
                        false -> " • " + stringResource(R.string.card_not_validated)
                        null -> ""
                    }
                    Text(via + valid, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
