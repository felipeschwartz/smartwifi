package top.felipeschwartz.smartwifi.ui

import android.os.PowerManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import top.felipeschwartz.smartwifi.AppLog
import top.felipeschwartz.smartwifi.R
import top.felipeschwartz.smartwifi.analysis.Analyzer
import top.felipeschwartz.smartwifi.analysis.AnalysisContext
import top.felipeschwartz.smartwifi.analysis.LogParser
import top.felipeschwartz.smartwifi.analysis.Msg
import top.felipeschwartz.smartwifi.analysis.Param
import top.felipeschwartz.smartwifi.analysis.RuleChange
import top.felipeschwartz.smartwifi.analysis.RuleLimits
import top.felipeschwartz.smartwifi.analysis.Suggestion
import top.felipeschwartz.smartwifi.analysis.withChange
import top.felipeschwartz.smartwifi.wifi.PairStore

/**
 * Cartão "Sugestões": o app lê o próprio log e propõe ajustes. Só aparece quando há algo a
 * mostrar. Nada é aplicado sozinho: o usuário toca em Aplicar, Ignorar ou Desfazer.
 */
@Composable
fun SuggestionsSection(store: PairStore) {
    val context = LocalContext.current
    var version by remember { mutableIntStateOf(0) } // muda ao aplicar/ignorar/desfazer
    var suggestions by remember { mutableStateOf<List<Suggestion>>(emptyList()) }
    var applied by remember { mutableStateOf(parseApplied(store.lastApplied)) }
    var message by remember { mutableStateOf<Msg?>(null) }

    LaunchedEffect(version) {
        while (true) {
            val ctx = AnalysisContext(
                rules = store.loadRules(),
                batteryExempt = (context.getSystemService(PowerManager::class.java))
                    ?.isIgnoringBatteryOptimizations(context.packageName) == true,
                smartWifiOffConfirmed = store.smartWifiOffConfirmed,
            )
            val ignored = store.ignoredSuggestions
            val result = withContext(Dispatchers.Default) {
                Analyzer.analyze(LogParser.parse(AppLog.readAllLines()), ctx)
            }
            suggestions = result.suggestions.filter { it.id !in ignored }
            delay(5 * 60_000L)
        }
    }

    if (suggestions.isEmpty() && applied == null && message == null) return

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.sug_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.sug_intro),
                style = MaterialTheme.typography.bodySmall,
            )
            message?.let { Text(it.text(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }

            applied?.let { ch ->
                Text(
                    stringResource(R.string.sug_applied, Msg(ch.param.labelKey).text(), ch.from, ch.to),
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedButton(onClick = {
                    val back = RuleChange(ch.param, ch.to, ch.from)
                    val r = store.loadRules().withChange(back)
                    val problem = RuleLimits.check(r)
                    if (problem != null) {
                        message = problem
                    } else {
                        store.updateRules(r)
                        store.lastApplied = ""
                        applied = null
                        message = null
                        AppLog.add("SUGESTÃO: desfeito (${ch.param.label}: ${ch.to} → ${ch.from} dBm).")
                        version++
                    }
                }) { Text(stringResource(R.string.sug_undo)) }
            }

            suggestions.forEach { s ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(s.title.text(), style = MaterialTheme.typography.titleSmall)
                    Text(s.reason.text(), style = MaterialTheme.typography.bodyMedium)
                    val change = s.change
                    if (change != null) {
                        Text(
                            stringResource(R.string.sug_change_line, Msg(change.param.labelKey).text(), change.from, change.to),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (change != null) {
                            Button(onClick = {
                                val r = store.loadRules().withChange(change)
                                val problem = RuleLimits.check(r)
                                if (problem != null) {
                                    message = problem
                                } else {
                                    store.updateRules(r)
                                    store.lastApplied = "${change.param.name}|${change.from}|${change.to}"
                                    applied = change
                                    message = null
                                    AppLog.add("SUGESTÃO: aplicada (${change.param.label}: ${change.from} → ${change.to} dBm).")
                                    version++
                                }
                            }) { Text(stringResource(R.string.sug_apply)) }
                        }
                        OutlinedButton(onClick = {
                            store.ignoredSuggestions = store.ignoredSuggestions + s.id
                            suggestions = suggestions.filter { it.id != s.id }
                        }) { Text(stringResource(if (change != null) R.string.sug_ignore else R.string.sug_got_it)) }
                    }
                }
            }
        }
    }
}

private fun parseApplied(raw: String): RuleChange? {
    val p = raw.split("|")
    if (p.size != 3) return null
    val param = Param.values().firstOrNull { it.name == p[0] } ?: return null
    val from = p[1].toIntOrNull() ?: return null
    val to = p[2].toIntOrNull() ?: return null
    return RuleChange(param, from, to)
}
