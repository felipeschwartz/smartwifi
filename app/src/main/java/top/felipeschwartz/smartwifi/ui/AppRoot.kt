package top.felipeschwartz.smartwifi.ui

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import top.felipeschwartz.smartwifi.AppLog
import top.felipeschwartz.smartwifi.i18n.LanguageStore
import top.felipeschwartz.smartwifi.service.WifiGuardService
import top.felipeschwartz.smartwifi.wifi.Band
import top.felipeschwartz.smartwifi.wifi.PairStore
import top.felipeschwartz.smartwifi.wifi.SuggestionManager
import top.felipeschwartz.smartwifi.wifi.WifiMonitor

private enum class Screen { LANGUAGE_FIRST, PERMISSIONS, SETUP, FINISH, HOME, AUTOMATION, ADVANCED, LANGUAGE }

/**
 * Envia as duas redes ao Android com preferência pelo 5 GHz (o ponto de partida do app).
 * Só faz algo se as redes estiverem cadastradas e as permissões concedidas.
 * Devolve a mensagem do Android (no idioma do app), ou null se não pôde enviar.
 */
internal fun applyInitialPreference(context: Context): String? {
    val pair = PairStore(context).load()
    if (!pair.isComplete || !hasAllPermissions(context)) return null
    val result = SuggestionManager(context).apply(pair, Band.GHZ_5)
    AppLog.add("Preferência inicial pelo 5 GHz: ${result.message}")
    return result.msg.resolve(context)
}

/**
 * Reenvia as redes ao Android depois de uma mudança de nome ou de senha, mantendo a banda preferida
 * do momento: 2,4 GHz se o celular está conectado nela, senão 5 GHz.
 * Devolve a mensagem do Android, ou null se não pôde enviar.
 */
internal fun refreshSuggestions(context: Context): String? {
    val pair = PairStore(context).load()
    if (!pair.isComplete || !hasAllPermissions(context)) return null
    val current = WifiMonitor(context).current()
    val prefer = if (current != null && pair.bandOf(current.ssid) == Band.GHZ_24) Band.GHZ_24 else Band.GHZ_5
    val result = SuggestionManager(context).apply(pair, prefer)
    AppLog.add("Sugestões atualizadas (preferência ${prefer.label}): ${result.message}")
    return result.msg.resolve(context)
}

/** Raiz do app: escolhe a tela e religa o serviço se a automação ficou ligada. */
@Composable
fun AppRoot(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val store = remember { PairStore(context) }
    // Primeiro uso: permissões, redes, ajustes finais (tela intermediária) e então o painel.
    // Quem já tinha tudo configurado antes desta versão (redes e automação ligada) vai direto ao painel.
    var screen by remember {
        val pair0 = store.load()
        if (!store.setupDone && pair0.isComplete && store.autoEnabled) store.setupDone = true
        mutableStateOf(
            when {
                // Primeiro uso: a escolha do idioma vem antes de tudo. Quem já usava o app fica em português.
                LanguageStore.chosen(context) == null -> Screen.LANGUAGE_FIRST
                store.setupDone -> Screen.HOME
                !hasAllPermissions(context) -> Screen.PERMISSIONS
                !pair0.isComplete -> Screen.SETUP
                else -> Screen.FINISH
            }
        )
    }

    /** Depois de salvar as redes: no primeiro uso segue para os ajustes finais; depois, volta ao painel. */
    fun afterSetup(): Screen =
        if (!store.setupDone && store.load().isComplete) Screen.FINISH else Screen.HOME

    // Se a automação ficou ligada e o serviço não está rodando (por exemplo, depois de reiniciar
    // o celular), religa o serviço agora que o app está aberto.
    LaunchedEffect(Unit) {
        val permissionsOk = hasAllPermissions(context)
        if (store.autoEnabled && !WifiGuardService.running && permissionsOk && store.load().isComplete) {
            AppLog.add("AUTO: religando o serviço.")
            ContextCompat.startForegroundService(context, Intent(context, WifiGuardService::class.java))
        }
    }

    BackHandler(enabled = screen != Screen.HOME && screen != Screen.LANGUAGE_FIRST) {
        screen = if (screen == Screen.FINISH) Screen.SETUP else Screen.HOME
    }

    when (screen) {
        // Ao escolher, a tela é recriada (para aplicar o idioma) e o app segue para as permissões.
        Screen.LANGUAGE_FIRST -> LanguageScreen(firstTime = true, onBack = { screen = Screen.PERMISSIONS }, modifier = modifier)
        Screen.LANGUAGE -> LanguageScreen(firstTime = false, onBack = { screen = Screen.HOME }, modifier = modifier)
        Screen.PERMISSIONS -> PermissionsScreen(
            onDone = { screen = if (store.load().isComplete) afterSetup() else Screen.SETUP },
            modifier = modifier,
        )
        Screen.SETUP -> SetupScreen(
            onDone = { screen = afterSetup() },
            modifier = modifier,
        )
        Screen.FINISH -> AutomationScreen(
            firstTime = true,
            onDone = {
                store.setupDone = true
                screen = Screen.HOME
            },
            modifier = modifier,
        )
        Screen.HOME -> HomeScreen(
            onOpenSetup = { screen = Screen.SETUP },
            onOpenAutomation = { screen = Screen.AUTOMATION },
            onOpenAdvanced = { screen = Screen.ADVANCED },
            onOpenLanguage = { screen = Screen.LANGUAGE },
            modifier = modifier,
        )
        Screen.AUTOMATION -> AutomationScreen(
            firstTime = false,
            onDone = { screen = Screen.HOME },
            modifier = modifier,
        )
        Screen.ADVANCED -> MainScreen(
            onBack = { screen = Screen.HOME },
            onOpenSetup = { screen = Screen.SETUP },
            modifier = modifier,
        )
    }
}
