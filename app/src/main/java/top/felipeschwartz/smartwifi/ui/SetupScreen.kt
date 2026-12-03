package top.felipeschwartz.smartwifi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import kotlinx.coroutines.delay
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
    var savedMessage by remember { mutableStateOf<String?>(null) }
    var showPass24 by remember { mutableStateOf(false) }
    var showPass5 by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    var saveCount by remember { mutableStateOf(0) }

    // Depois de salvar, rola até o fim para o usuário ver a mensagem e o botão "Continuar"
    // (o Android mostra, ao mesmo tempo, a notificação para autorizar as sugestões).
    LaunchedEffect(saveCount) {
        if (saveCount > 0) {
            delay(200) // espera o layout incluir a mensagem antes de rolar
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    /** Nome da rede a que o celular está conectado agora, ou null (e avisa o motivo). */
    fun currentNetworkName(): String? {
        val name = monitor.current()?.ssid
        if (name == null) {
            error = "Não consegui ler o nome da rede conectada. Conecte o celular a essa rede e confira as permissões."
        } else {
            error = null
        }
        return name
    }

    // imePadding: a tela encolhe quando o teclado abre, e o campo em foco rola para ficar visível.
    Column(
        modifier = modifier
            .imePadding()
            .verticalScroll(scrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Suas redes", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Informe a rede de 2,4 GHz e a de 5 GHz da sua casa. Elas precisam ter nomes diferentes " +
                "(por exemplo \"casa\" e \"casa5G\"). Digite exatamente como aparecem no Wi-Fi: " +
                "maiúsculas e minúsculas contam. Para não errar o nome, conecte o celular à rede e " +
                "toque em \"Usar atual\", dentro do campo. A senha de cada rede precisa ser WPA2.",
            style = MaterialTheme.typography.bodyMedium,
        )

        NetworkFields(
            title = "Rede de 2,4 GHz",
            ssid = ssid24,
            onSsid = { ssid24 = it },
            pass = pass24,
            onPass = { pass24 = it },
            showPass = showPass24,
            onToggleShow = { showPass24 = !showPass24 },
            onUseCurrent = { currentNetworkName()?.let { ssid24 = it } },
        )
        NetworkFields(
            title = "Rede de 5 GHz",
            ssid = ssid5,
            onSsid = { ssid5 = it },
            pass = pass5,
            onPass = { pass5 = it },
            showPass = showPass5,
            onToggleShow = { showPass5 = !showPass5 },
            onUseCurrent = { currentNetworkName()?.let { ssid5 = it } },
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
                    val stored = store.save(p)
                    if (!stored) error = "Não consegui proteger as senhas neste aparelho. Tente de novo."
                    else {
                    AppLog.add("Redes salvas: ${p.ssid24} / ${p.ssid5}")
                    val result = applyInitialPreference(context)
                    savedMessage = "Redes salvas. " +
                        if (result != null) {
                            "Preferência pelo 5 GHz enviada ao Android: $result " +
                                "Se o Android pedir autorização para o app sugerir redes, aceite."
                        } else {
                            "Elas serão enviadas ao Android quando as permissões estiverem concedidas."
                        }
                    saveCount++
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (savedMessage == null) "Salvar" else "Salvar de novo") }
        savedMessage?.let {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(it, style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("Continuar") }
                }
            }
        }
        OutlinedButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("Voltar") }

        // Folga no fim, para o último botão poder subir acima do teclado.
        Spacer(Modifier.height(24.dp))
    }
}

/** Um cartão com o nome e a senha de uma rede. */
@Composable
private fun NetworkFields(
    title: String,
    ssid: String,
    onSsid: (String) -> Unit,
    pass: String,
    onPass: (String) -> Unit,
    showPass: Boolean,
    onToggleShow: () -> Unit,
    onUseCurrent: () -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = ssid,
                onValueChange = onSsid,
                label = { Text("Nome da rede") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                trailingIcon = {
                    TextButton(onClick = onUseCurrent) { Text("Usar atual") }
                },
            )
            OutlinedTextField(
                value = pass,
                onValueChange = onPass,
                label = { Text("Senha") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    TextButton(onClick = onToggleShow) { Text(if (showPass) "Ocultar" else "Mostrar") }
                },
            )
        }
    }
}
