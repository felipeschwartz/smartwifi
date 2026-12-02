package top.felipeschwartz.smartwifi.ui

import android.content.Context
import android.os.PowerManager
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
import kotlinx.coroutines.delay
import top.felipeschwartz.smartwifi.AppLog
import top.felipeschwartz.smartwifi.service.WifiGuardService
import top.felipeschwartz.smartwifi.wifi.PairStore

/**
 * Ajustes da troca automática: o interruptor, a isenção da otimização de bateria e a confirmação
 * do "Wi-Fi inteligente" da Samsung. No primeiro uso ([firstTime]) é a tela intermediária que
 * termina no botão "Concluir configuração inicial"; depois, é aberta pelo painel.
 */
@Composable
fun AutomationScreen(
    firstTime: Boolean,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val store = remember { PairStore(context) }
    val powerManager = remember { context.getSystemService(Context.POWER_SERVICE) as PowerManager }

    var pair by remember { mutableStateOf(store.load()) }
    var granted by remember { mutableStateOf(hasAllPermissions(context)) }
    var batteryExempt by remember { mutableStateOf(powerManager.isIgnoringBatteryOptimizations(context.packageName)) }
    var autoOn by remember { mutableStateOf(store.autoEnabled) }
    var smartOff by remember { mutableStateOf(store.smartWifiOffConfirmed) }
    var forgot by remember { mutableStateOf(store.savedNetworksForgotten) }
    var suspected by remember { mutableStateOf(store.savedNetworkSuspected) }
    var serviceRunning by remember { mutableStateOf(WifiGuardService.running) }
    var message by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        granted = hasAllPermissions(context)
        if (granted) applyInitialPreference(context)
    }

    LaunchedEffect(Unit) {
        while (true) {
            pair = store.load()
            granted = hasAllPermissions(context)
            batteryExempt = powerManager.isIgnoringBatteryOptimizations(context.packageName)
            serviceRunning = WifiGuardService.running
            autoOn = store.autoEnabled
            suspected = store.savedNetworkSuspected
            delay(2000)
        }
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            if (firstTime) "Quase pronto" else "Ajustes da automação",
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            "Ligue a troca automática e faça os dois ajustes abaixo para ela funcionar bem no seu celular.",
            style = MaterialTheme.typography.bodyMedium,
        )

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
                                startGuard(context)
                                AppLog.add("AUTO: ligada pela tela de ajustes.")
                            }
                        } else {
                            store.autoEnabled = false
                            autoOn = false
                            message = null
                            stopGuard(context)
                            AppLog.add("AUTO: desligada pela tela de ajustes.")
                        }
                    })
                }
                message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (autoOn && !serviceRunning) {
                    Text(
                        "O serviço não está rodando agora. Ele é religado quando você abre o app.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }

        // --- Ajustes para a Samsung não atrapalhar ---
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Para funcionar bem", style = MaterialTheme.typography.titleMedium)
                CheckRow(
                    granted, "Permissões concedidas", "Conceder",
                    { permissionLauncher.launch(requiredPermissions()) },
                )
                CheckRow(
                    batteryExempt,
                    "App sem limite de bateria (evita que a Samsung suspenda o serviço)",
                    "Isentar",
                    {
                        if (!requestBatteryExemption(context)) {
                            message = "Não consegui abrir as configurações de bateria."
                        }
                    },
                )
                SavedNetworksRow(
                    checked = forgot,
                    names = if (pair.isComplete) "\"${pair.ssid24}\" e \"${pair.ssid5}\"" else "das suas duas redes",
                    onChange = {
                        forgot = it
                        store.savedNetworksForgotten = it
                        if (it) store.savedNetworkSuspected = false
                    },
                    onOpenWifi = {
                        if (!openWifiSettings(context)) message = "Não consegui abrir as configurações de Wi-Fi."
                    },
                )
                if (suspected) {
                    Text(
                        "O app detectou que o Android não usou a troca pedida: provavelmente ainda há uma rede salva com o mesmo nome.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                SmartWifiRow(smartOff) {
                    smartOff = it
                    store.smartWifiOffConfirmed = it
                }
            }
        }

        if (firstTime && (!batteryExempt || !smartOff || !forgot)) {
            Text(
                "Dica: sem esses ajustes a troca automática pode falhar. Você pode voltar aqui depois, " +
                    "em \"Ajustes da automação\", na tela inicial.",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) {
            Text(if (firstTime) "Concluir configuração inicial" else "Voltar")
        }
    }
}
