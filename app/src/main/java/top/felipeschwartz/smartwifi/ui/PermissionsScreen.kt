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
import androidx.compose.ui.res.stringResource
import top.felipeschwartz.smartwifi.AppLog
import top.felipeschwartz.smartwifi.R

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
        Text(stringResource(R.string.perm_welcome), style = MaterialTheme.typography.headlineSmall)
        Text(
            stringResource(R.string.perm_intro),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            stringResource(R.string.perm_list),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            stringResource(R.string.perm_choose),
            style = MaterialTheme.typography.bodyMedium,
        )

        Button(
            onClick = { launcher.launch(requiredPermissions()) },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.perm_grant)) }

        if (denied) {
            Text(
                stringResource(R.string.perm_denied),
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
            ) { Text(stringResource(R.string.perm_open_settings)) }
            OutlinedButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.perm_continue_anyway))
            }
        }
    }
}
