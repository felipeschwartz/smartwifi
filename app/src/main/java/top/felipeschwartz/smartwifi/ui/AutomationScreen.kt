package top.felipeschwartz.smartwifi.ui

import android.annotation.SuppressLint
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import top.felipeschwartz.smartwifi.AppLog
import top.felipeschwartz.smartwifi.R
import top.felipeschwartz.smartwifi.service.WifiGuardService
import top.felipeschwartz.smartwifi.wifi.PairStore

/**
 * Ajustes da troca automática: o interruptor, a isenção da otimização de bateria e a confirmação
 * do "Wi-Fi inteligente" da Samsung. No primeiro uso ([firstTime]) é a tela intermediária que
 * termina no botão "Concluir configuração inicial"; depois, é aberta pelo painel.
 */
// Os textos são lidos dentro de ações (toques), e trocar o idioma recria a tela: não há texto velho.
@SuppressLint("LocalContextGetResourceValueCall")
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
            stringResource(if (firstTime) R.string.auto_title_first else R.string.auto_title),
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            stringResource(R.string.auto_intro),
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
                        Text(stringResource(R.string.auto_switch_title), style = MaterialTheme.typography.titleMedium)
                        Text(
                            stringResource(R.string.auto_switch_desc),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Switch(checked = autoOn, onCheckedChange = { on ->
                        if (on) {
                            if (!pair.isComplete) {
                                message = context.getString(R.string.auto_msg_setup_first)
                            } else if (!granted) {
                                message = context.getString(R.string.auto_msg_grant_first)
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
                        stringResource(R.string.home_service_stopped),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }

        // --- Ajustes para a Samsung não atrapalhar ---
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.auto_works_well), style = MaterialTheme.typography.titleMedium)
                CheckRow(
                    granted, stringResource(R.string.auto_perm_ok), stringResource(R.string.auto_grant_short),
                    { permissionLauncher.launch(requiredPermissions()) },
                )
                CheckRow(
                    batteryExempt,
                    stringResource(R.string.auto_battery),
                    stringResource(R.string.auto_exempt),
                    {
                        if (!requestBatteryExemption(context)) {
                            message = context.getString(R.string.auto_msg_battery_fail)
                        }
                    },
                )
                SavedNetworksRow(
                    checked = forgot,
                    names = if (pair.isComplete) stringResource(R.string.auto_names_pair, pair.ssid24, pair.ssid5) else stringResource(R.string.auto_names_fallback),
                    onChange = {
                        forgot = it
                        store.savedNetworksForgotten = it
                        if (it) store.savedNetworkSuspected = false
                    },
                    onOpenWifi = {
                        if (!openWifiSettings(context)) message = context.getString(R.string.auto_msg_wifi_fail)
                    },
                )
                if (suspected) {
                    Text(
                        stringResource(R.string.auto_suspected),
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
                stringResource(R.string.auto_tip),
                style = MaterialTheme.typography.bodySmall,
            )
        }

        Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(if (firstTime) R.string.auto_finish else R.string.back))
        }
    }
}
