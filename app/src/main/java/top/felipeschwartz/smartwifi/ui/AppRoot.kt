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
import top.felipeschwartz.smartwifi.service.WifiGuardService
import top.felipeschwartz.smartwifi.wifi.Band
import top.felipeschwartz.smartwifi.wifi.PairStore
import top.felipeschwartz.smartwifi.wifi.SuggestionManager

private enum class Screen { PERMISSIONS, HOME, SETUP, ADVANCED }

/**
 * Envia as duas redes ao Android com preferência pelo 5 GHz (o ponto de partida do app).
 * Só faz algo se as redes estiverem cadastradas e as permissões concedidas.
 * Devolve a mensagem do Android, ou null se não pôde enviar.
 */
internal fun applyInitialPreference(context: Context): String? {
    val pair = PairStore(context).load()
    if (!pair.isComplete || !hasAllPermissions(context)) return null
    val result = SuggestionManager(context).apply(pair, Band.GHZ_5)
    AppLog.add("Preferência inicial pelo 5 GHz: ${result.message}")
    return result.message
}

/** Raiz do app: escolhe a tela e religa o serviço se a automação ficou ligada. */
@Composable
fun AppRoot(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val store = remember { PairStore(context) }
    // Primeiro uso: permissões, depois redes. Com as redes já cadastradas, vai direto para o início.
    var screen by remember {
        mutableStateOf(
            when {
                store.load().isComplete -> Screen.HOME
                !hasAllPermissions(context) -> Screen.PERMISSIONS
                else -> Screen.SETUP
            }
        )
    }

    // Se a automação ficou ligada e o serviço não está rodando (por exemplo, depois de reiniciar
    // o celular), religa o serviço agora que o app está aberto.
    LaunchedEffect(Unit) {
        val permissionsOk = hasAllPermissions(context)
        if (store.autoEnabled && !WifiGuardService.running && permissionsOk && store.load().isComplete) {
            AppLog.add("AUTO: religando o serviço.")
            ContextCompat.startForegroundService(context, Intent(context, WifiGuardService::class.java))
        }
    }

    BackHandler(enabled = screen != Screen.HOME) {
        screen = Screen.HOME
    }

    when (screen) {
        Screen.PERMISSIONS -> PermissionsScreen(
            onDone = { screen = if (store.load().isComplete) Screen.HOME else Screen.SETUP },
            modifier = modifier,
        )
        Screen.HOME -> HomeScreen(
            onOpenSetup = { screen = Screen.SETUP },
            onOpenAdvanced = { screen = Screen.ADVANCED },
            modifier = modifier,
        )
        Screen.SETUP -> SetupScreen(
            onDone = { screen = Screen.HOME },
            modifier = modifier,
        )
        Screen.ADVANCED -> MainScreen(
            onBack = { screen = Screen.HOME },
            modifier = modifier,
        )
    }
}
