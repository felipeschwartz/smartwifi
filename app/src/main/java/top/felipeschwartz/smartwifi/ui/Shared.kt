package top.felipeschwartz.smartwifi.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import top.felipeschwartz.smartwifi.R
import top.felipeschwartz.smartwifi.analysis.Msg
import top.felipeschwartz.smartwifi.rules.Rules
import top.felipeschwartz.smartwifi.service.WifiGuardService
import top.felipeschwartz.smartwifi.wifi.Band
import top.felipeschwartz.smartwifi.wifi.NetworkPair
import top.felipeschwartz.smartwifi.wifi.PairStore

/** Qualidade do sinal, que define a cor dos cartões (verde, amarelo, vermelho). */
internal enum class Quality { GOOD, FAIR, BAD }

/**
 * 5 GHz: usa os mesmos limiares da regra de troca (bom a partir do limite de volta; ruim abaixo do
 * limite de saída, que é quando o app passa para o 2,4 GHz). 2,4 GHz: cortes fixos.
 */
internal fun signalQuality(band: Band, rssi: Int, rules: Rules): Quality =
    if (band == Band.GHZ_5) {
        when {
            rssi >= rules.return5Dbm -> Quality.GOOD
            rssi >= rules.leave5Dbm -> Quality.FAIR
            else -> Quality.BAD
        }
    } else {
        when {
            rssi >= -70 -> Quality.GOOD
            rssi >= -80 -> Quality.FAIR
            else -> Quality.BAD
        }
    }

@Composable
internal fun qualityText(q: Quality): String = stringResource(
    when (q) {
        Quality.GOOD -> R.string.quality_good
        Quality.FAIR -> R.string.quality_fair
        Quality.BAD -> R.string.quality_bad
    }
)

private fun bandRes(b: Band): Int = when (b) {
    Band.GHZ_24 -> R.string.band_24
    Band.GHZ_5 -> R.string.band_5
    Band.GHZ_6 -> R.string.band_6
    Band.UNKNOWN -> R.string.band_unknown
}

/** Nome da banda no idioma do app (os logs continuam usando [Band.label], em português). */
@Composable
internal fun Band.localized(): String = stringResource(bandRes(this))

internal fun Band.localized(context: Context): String = context.getString(bandRes(this))

/** Texto da via de saída da internet ([net.via], valores internos em português) no idioma do app. */
@Composable
internal fun viaText(via: String): String = stringResource(
    when (via) {
        "Wi-Fi" -> R.string.via_wifi
        "dados móveis" -> R.string.via_mobile
        "nenhuma" -> R.string.via_none
        else -> R.string.via_other
    }
)

/** Resolve um [Msg] (chave + argumentos) no idioma do app. Chave desconhecida vira a própria chave. */
internal fun Msg.resolve(context: Context): String {
    val id = context.resources.getIdentifier(key, "string", context.packageName)
    if (id == 0) return key
    val resolved = args.map { if (it is Msg) it.resolve(context) else it }
    return context.getString(id, *resolved.toTypedArray())
}

@Composable
internal fun Msg.text(): String = resolve(LocalContext.current)

/** Verde (bom), amarelo (razoável), vermelho (ruim); sem dados, a cor padrão do tema. */
@Composable
internal fun qualityCardColors(q: Quality?): CardColors = when (q) {
    Quality.GOOD -> CardDefaults.cardColors(containerColor = Color(0xFF2E7D32), contentColor = Color.White)
    Quality.FAIR -> CardDefaults.cardColors(containerColor = Color(0xFFF9A825), contentColor = Color(0xFF1B1B1B))
    Quality.BAD -> CardDefaults.cardColors(containerColor = Color(0xFFC62828), contentColor = Color.White)
    null -> CardDefaults.cardColors()
}

/** Confere o par de redes. Devolve a mensagem do problema, ou null se está tudo certo. */
internal fun validatePair(context: Context, p: NetworkPair): String? = when {
    p.ssid24.isBlank() || p.ssid5.isBlank() -> context.getString(R.string.validate_fill_names)
    p.ssid24 == p.ssid5 -> context.getString(R.string.validate_different)
    p.pass24.length !in 8..63 || p.pass5.length !in 8..63 ->
        context.getString(R.string.validate_password)
    else -> null
}

/** Abre o pedido para isentar o app da otimização de bateria. Devolve false se não conseguiu abrir. */
internal fun requestBatteryExemption(context: Context): Boolean {
    return try {
        context.startActivity(
            Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:${context.packageName}"),
            )
        )
        true
    } catch (e: Exception) {
        try {
            context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            true
        } catch (e2: Exception) {
            false
        }
    }
}

/** Abre a página do app nas configurações do Android (de lá se chega a "Bateria"). */
internal fun openAppSettings(context: Context): Boolean = try {
    context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
    )
    true
} catch (e: Exception) {
    false
}

/** Abre as configurações de Wi-Fi do Android. Devolve false se não conseguiu abrir. */
internal fun openWifiSettings(context: Context): Boolean = try {
    context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
    true
} catch (e: Exception) {
    false
}

internal fun startGuard(context: Context) {
    ContextCompat.startForegroundService(context, Intent(context, WifiGuardService::class.java))
}

/** Para o serviço a pedido do app: apaga a marca "estou vivo", para não contar como encerrado pelo Android. */
internal fun stopGuard(context: Context) {
    PairStore(context).serviceAlive = false
    context.stopService(Intent(context, WifiGuardService::class.java))
}

/** Uma linha da lista "Para funcionar bem": ✓ quando está certo, ou um botão para resolver. */
@Composable
internal fun CheckRow(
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
            Button(onClick = onAction) { Text(actionLabel) }
        }
    }
}

/** Caixa para o usuário confirmar que desativou o "Wi-Fi inteligente" da Samsung. */
@Composable
internal fun SmartWifiRow(checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Text(
            stringResource(R.string.smart_wifi_check),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * Pede para o usuário esquecer, nas configurações do Wi-Fi, as redes salvas com o mesmo nome:
 * o app não pode fazer isso (o Android bloqueia), e com elas salvas o Android ignora as sugestões.
 */
@Composable
internal fun SavedNetworksRow(
    checked: Boolean,
    names: String,
    onChange: (Boolean) -> Unit,
    onOpenWifi: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Checkbox(checked = checked, onCheckedChange = onChange)
            Text(
                stringResource(R.string.saved_networks_check, names),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
        }
        Button(onClick = onOpenWifi) { Text(stringResource(R.string.open_wifi_settings)) }
    }
}
