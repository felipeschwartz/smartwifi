package top.felipeschwartz.smartwifi.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import top.felipeschwartz.smartwifi.AppLog
import top.felipeschwartz.smartwifi.R
import top.felipeschwartz.smartwifi.i18n.AppLanguage
import top.felipeschwartz.smartwifi.i18n.LanguageStore
import top.felipeschwartz.smartwifi.service.WifiGuardService

internal fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/** Nome do idioma no botão. "Automático" é bilíngue na primeira tela, quando nenhum idioma foi escolhido. */
@Composable
private fun languageLabel(language: AppLanguage, firstTime: Boolean): String = when {
    language != AppLanguage.AUTO -> language.nativeName
    firstTime -> "Automatic / Automático"
    else -> stringResource(R.string.language_auto)
}

/**
 * Escolha do idioma. No primeiro uso ([firstTime]) nenhum idioma foi escolhido ainda, então o texto
 * aparece nos dois idiomas. Depois, a tela abre pelo painel e usa o idioma atual, com um botão Voltar.
 *
 * Ao escolher, o idioma é gravado e a tela é recriada para aplicá-lo. Se o serviço estiver rodando,
 * ele é reiniciado para que a notificação fixa também mude de idioma.
 */
@Composable
fun LanguageScreen(
    firstTime: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val current = LanguageStore.chosen(context)

    fun choose(language: AppLanguage) {
        if (language == current) {
            onBack()
            return
        }
        LanguageStore.save(context, language)
        AppLog.add("IDIOMA: ${language.tag}")
        if (WifiGuardService.running) {
            stopGuard(context)
            startGuard(context)
        }
        context.findActivity()?.recreate()
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (firstTime) {
            Text("Language / Idioma", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Choose the app language. You can change it later in the app.\n" +
                    "Escolha o idioma do app. Você pode mudar depois, no próprio app.",
                style = MaterialTheme.typography.bodyLarge,
            )
        } else {
            Text(stringResource(R.string.language_title), style = MaterialTheme.typography.headlineMedium)
            Text(stringResource(R.string.language_intro), style = MaterialTheme.typography.bodyLarge)
        }

        AppLanguage.values().forEach { language ->
            val selected = language == current
            if (selected && !firstTime) {
                Button(onClick = { choose(language) }, modifier = Modifier.fillMaxWidth()) {
                    Text("✓ " + languageLabel(language, firstTime))
                }
            } else if (firstTime) {
                Button(onClick = { choose(language) }, modifier = Modifier.fillMaxWidth()) {
                    Text(languageLabel(language, firstTime))
                }
            } else {
                OutlinedButton(onClick = { choose(language) }, modifier = Modifier.fillMaxWidth()) {
                    Text(languageLabel(language, firstTime))
                }
            }
        }

        if (!firstTime) {
            OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.back))
            }
        }
    }
}
