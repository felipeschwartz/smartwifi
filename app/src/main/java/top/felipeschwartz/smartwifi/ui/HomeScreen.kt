package top.felipeschwartz.smartwifi.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import top.felipeschwartz.smartwifi.AppLog
import top.felipeschwartz.smartwifi.service.WifiGuardService
import top.felipeschwartz.smartwifi.wifi.Band
import top.felipeschwartz.smartwifi.wifi.Connection
import top.felipeschwartz.smartwifi.wifi.InternetState
import top.felipeschwartz.smartwifi.wifi.PairStore
import top.felipeschwartz.smartwifi.wifi.WifiMonitor

private enum class Level { OK, WARN, BAD, INFO }

/** Rótulo simples para o sinal, com cortes diferentes para cada banda. */
private fun qualityLabel(band: Band, rssi: Int): String =
    if (band == Band.GHZ_5) {
        when {
            rssi >= -55 -> "excelente"
            rssi >= -65 -> "boa"
            rssi >= -75 -> "regular"
            else -> "fraca"
        }
    } else {
        when {
            rssi >= -60 -> "excelente"
            rssi >= -70 -> "boa"
            rssi >= -80 -> "regular"
            else -> "fraca"
        }
    }

/** Tela inicial: o estado em uma olhada, o interruptor e o que falta para funcionar bem. */
@Composable
fun HomeScreen(
    onOpenSetup: () -> Unit,
    onOpenAdvanced: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val store = remember { PairStore(context) }
    val monitor = remember { WifiMonitor(context) }
    val powerManager = remember { context.getSystemService(Context.POWER_SERVICE) as PowerManager }

    var pair by remember { mutableStateOf(store.load()) }
    var connection by remember { mutableStateOf<Connection?>(null) }
    var internet by remember { mutableStateOf<InternetState?>(null) }
    var granted by remember { mutableStateOf(false) }
    var batteryExempt by remember { mutableStateOf(false) }
    var serviceRunning by remember { mutableStateOf(false) }
    var autoOn by remember { mutableStateOf(store.autoEnabled) }
    var smartOff by remember { mutableStateOf(store.smartWifiOffConfirmed) }
    var lastSwitch by remember { mutableStateOf(store.lastSwitch) }
    var message by remember { mutableStateOf<String?>(null) }

    fun hasPermissions() = requiredPermissions().all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        granted = hasPermissions()
        if (granted) applyInitialPreference(context)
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
                message = "Não consegui abrir as configurações de bateria."
            }
        }
    }

    // Atualiza o estado a cada 2 s enquanto esta tela está aberta.
    LaunchedEffect(Unit) {
        while (true) {
            pair = store.load()
            granted = hasPermissions()
            batteryExempt = powerManager.isIgnoringBatteryOptimizations(context.packageName)
            serviceRunning = WifiGuardService.running
            autoOn = store.autoEnabled
            lastSwitch = store.lastSwitch
            connection = monitor.current()
            internet = monitor.internet()
            delay(2000)
        }
    }

    val c = connection
    val net = internet
    val inPair = pair.bandOf(c?.ssid)
    val weak = inPair != null && c != null && qualityLabel(inPair, c.rssiDbm) == "fraca"

    val title: String
    val subtitle: String
    val level: Level
    if (!pair.isComplete) {
        title = "Falta configurar"
        subtitle = "Informe as duas redes da sua casa para começar."
        level = Level.WARN
    } else if (c == null) {
        title = "Sem Wi-Fi"
        subtitle = if (net?.via == "dados móveis") "Usando dados móveis." else "Sem conexão com a internet."
        level = Level.BAD
    } else if (inPair == null) {
        title = "Conectado a ${c.ssid ?: "outra rede"}"
        subtitle = "Fora das redes configuradas: o app não interfere."
        level = Level.INFO
    } else {
        title = "Wi-Fi ${inPair.label}"
        subtitle = "${c.ssid} • sinal ${qualityLabel(inPair, c.rssiDbm)} (${c.rssiDbm} dBm)"
        level = if (weak) Level.WARN else Level.OK
    }
    val container = when (level) {
        Level.OK -> MaterialTheme.colorScheme.primaryContainer
        Level.WARN -> MaterialTheme.colorScheme.tertiaryContainer
        Level.BAD -> MaterialTheme.colorScheme.errorContainer
        Level.INFO -> MaterialTheme.colorScheme.surfaceVariant
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Smart Wifi", style = MaterialTheme.typography.headlineMedium)

        // --- Estado atual ---
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = container),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.headlineSmall)
                Text(subtitle, style = MaterialTheme.typography.bodyLarge)
                if (c != null && net?.via == "dados móveis") {
                    Text(
                        "Atenção: a internet está saindo pelos dados móveis.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }

        // --- Interruptor ---
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Troca automática", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Passa para o 2,4 GHz quando o 5 GHz está fraco e volta ao 5 GHz quando melhora.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Switch(checked = autoOn, onCheckedChange = { on ->
                        if (on) {
                            if (!pair.isComplete) {
                                message = "Configure as duas redes antes de ligar."
                            } else if (!granted) {
                                message = "Conceda as permissões antes de ligar."
                            } else {
                                store.autoEnabled = true
                                autoOn = true
                                message = null
                                ContextCompat.startForegroundService(
                                    context, Intent(context, WifiGuardService::class.java)
                                )
                                AppLog.add("AUTO: ligada pela tela inicial.")
                            }
                        } else {
                            store.autoEnabled = false
                            autoOn = false
                            message = null
                            context.stopService(Intent(context, WifiGuardService::class.java))
                            AppLog.add("AUTO: desligada pela tela inicial.")
                        }
                    })
                }
                message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (lastSwitch.isNotBlank()) {
                    Text("Última troca: $lastSwitch", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        // --- O que falta para funcionar bem ---
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Para funcionar bem", style = MaterialTheme.typography.titleMedium)
                CheckRow(pair.isComplete, "Redes configuradas", "Configurar", onOpenSetup)
                CheckRow(
                    granted, "Permissões concedidas", "Conceder",
                    { permissionLauncher.launch(requiredPermissions()) },
                )
                CheckRow(
                    batteryExempt, "Sem limite de bateria para o app (evita que a Samsung o suspenda)",
                    "Isentar", { requestBatteryExemption() },
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Checkbox(checked = smartOff, onCheckedChange = {
                        smartOff = it
                        store.smartWifiOffConfirmed = it
                    })
                    Text(
                        "Já desativei o \"Wi-Fi inteligente\" (trocar para dados móveis) nas configurações " +
                            "do Wi-Fi da Samsung. Sem isso, o Android pode mandar a internet para os dados móveis.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (autoOn && !serviceRunning) {
                    Text(
                        "O serviço não está rodando. Abra esta tela com a troca automática ligada para religá-lo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }

        OutlinedButton(onClick = onOpenSetup, modifier = Modifier.fillMaxWidth()) {
            Text("Configurar redes")
        }
        OutlinedButton(onClick = onOpenAdvanced, modifier = Modifier.fillMaxWidth()) {
            Text("Avançado (painel técnico e log)")
        }
    }
}

@Composable
private fun CheckRow(
    ok: Boolean,
    text: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            if (ok) "✓" else "•",
            style = MaterialTheme.typography.titleMedium,
            color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
        )
        Text(text, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        if (!ok) {
            OutlinedButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}
