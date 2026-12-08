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
                    Text("Faltam permissões", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Sem elas o app não consegue ler a rede e o sinal.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Button(onClick = { permissionLauncher.launch(requiredPermissions()) }) {
                        Text("Conceder permissões")
                    }
                }
            }
        }

        if (!pair.isComplete) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Falta configurar as redes", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Informe a rede de 2,4 GHz e a de 5 GHz da sua casa para começar.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Button(onClick = onOpenSetup) { Text("Configurar redes") }
                }
            }
        }

        // --- Aviso: o Android não usou a troca pedida (provável rede salva com o mesmo nome) ---
        if (suspected && pair.isComplete) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Atenção: rede salva no Android",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Text(
                        "O app pediu uma troca de banda, mas o Android não usou a sugestão do app. Isso acontece " +
                            "quando as redes \"${pair.ssid24}\" e \"${pair.ssid5}\" estão salvas no Wi-Fi do celular. " +
                            "Esqueça as duas: Configurações > Conexões > Wi-Fi > engrenagem ao lado da rede > Esquecer.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { openWifiSettings(context) }) { Text("Abrir Wi-Fi") }
                        OutlinedButton(onClick = {
                            store.savedNetworkSuspected = false
                            store.savedNetworksForgotten = true
                            suspected = false
                        }) { Text("Já esqueci") }
                    }
                }
            }
        }

        // --- Conectado fora do par (ou sem Wi-Fi) ---
        if (c == null || inPair == null) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Rede conectada", style = MaterialTheme.typography.labelLarge)
                    if (c == null) {
                        Text("Sem Wi-Fi", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            if (net?.via == "dados móveis") "Usando dados móveis." else "Sem conexão com a internet.",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    } else {
                        Text(c.ssid ?: "(nome oculto)", style = MaterialTheme.typography.headlineSmall)
                        Text("${c.band.label} • ${c.rssiDbm} dBm", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Fora das redes configuradas: o app não interfere.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }

        // --- O par de redes ---
        if (pair.isComplete) {
            Text("Suas redes", style = MaterialTheme.typography.titleMedium)
            NetworkCard(Band.GHZ_5, pair.ssid5, connection, scan, rules, net)
            NetworkCard(Band.GHZ_24, pair.ssid24, connection, scan, rules, net)
            Text(
                "Verde: sinal bom • Amarelo: razoável • Vermelho: ruim (no 5 GHz, é quando o app passa para o 2,4 GHz).",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        // --- Sugestões do analisador (só aparece se houver algo) ---
        SuggestionsSection(store)

        // --- Estado da automação ---
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "Troca automática: " + if (autoOn) "ligada" else "desligada",
                    style = MaterialTheme.typography.titleMedium,
                )
                if (autoOn && !serviceRunning) {
                    Text(
                        "O serviço não está rodando agora. Ele é religado quando você abre o app.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (lastSwitch.isNotBlank()) {
                    Text("Última troca: $lastSwitch", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        OutlinedButton(onClick = onOpenAutomation, modifier = Modifier.fillMaxWidth()) {
            Text("Ajustes da automação")
        }
        OutlinedButton(onClick = onOpenSetup, modifier = Modifier.fillMaxWidth()) {
            Text("Redes")
        }
        OutlinedButton(onClick = onOpenAdvanced, modifier = Modifier.fillMaxWidth()) {
            Text("Avançado (painel técnico e log)")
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
                if (current) "${band.label} • conectada agora" else band.label,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(ssid, style = MaterialTheme.typography.headlineSmall)
            if (rssi == null || quality == null) {
                Text(
                    "Não detectada agora (fora de alcance ou varredura antiga).",
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                Text(
                    "$rssi dBm • sinal ${qualityText(quality).lowercase()}",
                    style = MaterialTheme.typography.titleMedium,
                )
                if (!current && seen != null) {
                    Text("visto há ${seen.ageMs / 1000} s", style = MaterialTheme.typography.bodySmall)
                }
                if (band == Band.GHZ_5 && quality == Quality.BAD) {
                    Text(
                        "Abaixo de ${rules.leave5Dbm} dBm: o app passa para o 2,4 GHz, se ele estiver disponível.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            // Detalhes só no cartão da rede em que o celular está conectado.
            if (current && connection != null) {
                Text(
                    "Velocidade do link: ${connection.linkSpeedMbps} Mbps",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "Ponto de acesso: ${connection.bssid ?: "indisponível"}",
                    style = MaterialTheme.typography.bodySmall,
                )
                net?.let {
                    val via = if (it.via == "dados móveis") "pelos dados móveis" else "pelo Wi-Fi"
                    val valid = when (it.wifiValidated) {
                        true -> " • Wi-Fi com internet validada"
                        false -> " • Wi-Fi sem internet validada"
                        null -> ""
                    }
                    Text("Internet saindo $via$valid", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
