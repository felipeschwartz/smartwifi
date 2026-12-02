package top.felipeschwartz.smartwifi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import top.felipeschwartz.smartwifi.AppLog
import top.felipeschwartz.smartwifi.wifi.NetworkPair
import top.felipeschwartz.smartwifi.wifi.PairStore
import top.felipeschwartz.smartwifi.wifi.WifiMonitor

/** Cadastro do par de redes (2,4 GHz e 5 GHz) com validação e atalhos para evitar erros de digitação. */
@Composable
fun SetupScreen(
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val store = remember { PairStore(context) }
    val monitor = remember { WifiMonitor(context) }
    val saved = remember { store.load() }

    var ssid24 by remember { mutableStateOf(saved.ssid24) }
    var pass24 by remember { mutableStateOf(saved.pass24) }
    var ssid5 by remember { mutableStateOf(saved.ssid5) }
    var pass5 by remember { mutableStateOf(saved.pass5) }
    var error by remember { mutableStateOf<String?>(null) }
    var showPass24 by remember { mutableStateOf(false) }
    var showPass5 by remember { mutableStateOf(false) }
    var savedMessage by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Suas redes", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Informe a rede de 2,4 GHz e a de 5 GHz da sua casa. Elas precisam ter nomes diferentes " +
                "(por exemplo \"casa\" e \"casa5G\"). Digite exatamente como aparecem no Wi-Fi: " +
                "maiúsculas e minúsculas contam. A senha de cada rede precisa ser WPA2.",
            style = MaterialTheme.typography.bodyMedium,
        )

        OutlinedTextField(
            value = ssid24, onValueChange = { ssid24 = it },
            label = { Text("Nome da rede 2,4 GHz") },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        TextButton(onClick = {
            val name = monitor.current()?.ssid
            if (name != null) ssid24 = name else error = "Não consegui ler o nome da rede conectada (falta permissão?)."
        }) { Text("Usar a rede conectada agora") }
        OutlinedTextField(
            value = pass24, onValueChange = { pass24 = it },
            label = { Text("Senha da rede 2,4 GHz") },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
            visualTransformation = if (showPass24) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            trailingIcon = {
                TextButton(onClick = { showPass24 = !showPass24 }) {
                    Text(if (showPass24) "Ocultar" else "Mostrar")
                }
            },
        )

        OutlinedTextField(
            value = ssid5, onValueChange = { ssid5 = it },
            label = { Text("Nome da rede 5 GHz") },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        TextButton(onClick = {
            val name = monitor.current()?.ssid
            if (name != null) ssid5 = name else error = "Não consegui ler o nome da rede conectada (falta permissão?)."
        }) { Text("Usar a rede conectada agora") }
        OutlinedTextField(
            value = pass5, onValueChange = { pass5 = it },
            label = { Text("Senha da rede 5 GHz") },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
            visualTransformation = if (showPass5) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            trailingIcon = {
                TextButton(onClick = { showPass5 = !showPass5 }) {
                    Text(if (showPass5) "Ocultar" else "Mostrar")
                }
            },
        )

        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        Button(
            onClick = {
                val p = NetworkPair(ssid24.trim(), pass24, ssid5.trim(), pass5)
                val problem: String? = when {
                    p.ssid24.isBlank() || p.ssid5.isBlank() -> "Preencha o nome das duas redes."
                    p.ssid24 == p.ssid5 -> "Os nomes das duas redes precisam ser diferentes."
                    p.pass24.length !in 8..63 || p.pass5.length !in 8..63 ->
                        "A senha de cada rede precisa ter de 8 a 63 caracteres."
                    else -> null
                }
                error = problem
                if (problem == null) {
                    store.save(p)
                    AppLog.add("Redes salvas: ${p.ssid24} / ${p.ssid5}")
                    val result = applyInitialPreference(context)
                    savedMessage = "Redes salvas. " +
                        if (result != null) {
                            "Preferência pelo 5 GHz enviada ao Android: $result " +
                                "Se o Android pedir autorização para o app sugerir redes, aceite."
                        } else {
                            "Elas serão enviadas ao Android quando as permissões estiverem concedidas."
                        }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (savedMessage == null) "Salvar" else "Salvar de novo") }
        savedMessage?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium)
            Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("Continuar") }
        }
        OutlinedButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("Voltar") }
    }
}
