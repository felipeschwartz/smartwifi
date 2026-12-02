package top.felipeschwartz.smartwifi.ui

import android.content.Intent
import android.content.pm.PackageManager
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
import top.felipeschwartz.smartwifi.wifi.PairStore

private enum class Screen { HOME, SETUP, ADVANCED }

/** Raiz do app: escolhe a tela e religa o serviço se a automação ficou ligada. */
@Composable
fun AppRoot(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val store = remember { PairStore(context) }
    var screen by remember {
        mutableStateOf(if (store.load().isComplete) Screen.HOME else Screen.SETUP)
    }

    // Se a automação ficou ligada e o serviço não está rodando (por exemplo, depois de reiniciar
    // o celular), religa o serviço agora que o app está aberto.
    LaunchedEffect(Unit) {
        val permissionsOk = requiredPermissions().all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
        if (store.autoEnabled && !WifiGuardService.running && permissionsOk && store.load().isComplete) {
            AppLog.add("AUTO: religando o serviço.")
            ContextCompat.startForegroundService(context, Intent(context, WifiGuardService::class.java))
        }
    }

    BackHandler(enabled = screen != Screen.HOME) {
        screen = Screen.HOME
    }

    when (screen) {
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
