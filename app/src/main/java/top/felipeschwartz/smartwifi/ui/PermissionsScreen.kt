package top.felipeschwartz.smartwifi.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import top.felipeschwartz.smartwifi.AppLog

/** Primeiro passo do primeiro uso: pedir as permissões, antes de cadastrar as redes. */
@Composable
fun PermissionsScreen(
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var denied by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        if (hasAllPermissions(context)) {
            AppLog.add("Permissões concedidas.")
            // Se as redes já estiverem cadastradas, envia a preferência pelo 5 GHz ao Android.
            applyInitialPreference(context)
            onDone()
        } else {
            AppLog.add("Permissões negadas ou incompletas.")
            denied = true
        }
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Bem-vindo ao Smart Wifi", style = MaterialTheme.typography.headlineSmall)
        Text(
            "O app troca sozinho entre as redes de 2,4 GHz e de 5 GHz da sua casa. " +
                "Antes de cadastrar as redes, ele precisa de algumas permissões:",
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            "• Localização: o Android só deixa um app ler o nome e o sinal das redes Wi-Fi com essa " +
                "permissão. O app não consulta o GPS nem guarda a sua posição.\n" +
                "• Dispositivos Wi-Fi por perto: para ver as redes ao redor.\n" +
                "• Notificações: para o aviso fixo do serviço e o lembrete depois de reiniciar o celular.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            "Quando o Android perguntar, escolha a localização \"Precisa\" (não \"Aproximada\") " +
                "e \"Durante o uso do app\".",
            style = MaterialTheme.typography.bodyMedium,
        )

        Button(
            onClick = { launcher.launch(requiredPermissions()) },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Conceder permissões") }

        if (denied) {
            Text(
                "Faltam permissões. Sem elas o app não consegue ler as redes. Se o Android não " +
                    "mostrar mais o pedido, abra as configurações do app e conceda lá.",
                color = MaterialTheme.colorScheme.error,
            )
            OutlinedButton(
                onClick = {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:${context.packageName}"),
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Abrir configurações do app") }
            OutlinedButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) {
                Text("Continuar mesmo assim")
            }
        }
    }
}
