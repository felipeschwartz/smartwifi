package top.felipeschwartz.smartwifi

import android.os.Bundle
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import top.felipeschwartz.smartwifi.i18n.LanguageStore
import top.felipeschwartz.smartwifi.ui.AppRoot
import top.felipeschwartz.smartwifi.ui.theme.SmartWifiTheme

class MainActivity : ComponentActivity() {
    /** Aplica o idioma escolhido no app (e não o do sistema) aos textos desta tela. */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageStore.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppLog.init(this)
        enableEdgeToEdge()
        setContent {
            SmartWifiTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    AppRoot(modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding))
                }
            }
        }
    }
}
