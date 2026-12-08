package top.felipeschwartz.smartwifi.ui

import android.annotation.SuppressLint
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
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import top.felipeschwartz.smartwifi.AppLog
import top.felipeschwartz.smartwifi.R
import top.felipeschwartz.smartwifi.wifi.Band
import top.felipeschwartz.smartwifi.wifi.NetworkPair
import top.felipeschwartz.smartwifi.wifi.PairStore
import top.felipeschwartz.smartwifi.wifi.WifiMonitor

private enum class Field { NAME, PASSWORD }

/** O que o usuário está mudando agora: o nome ou a senha de uma das redes. */
private data class Edit(val band: Band, val field: Field)

/**
 * Tela Redes.
 *
 * - **Primeiro uso** (ainda não há redes completas): formulário com nome e senha das duas redes.
 * - **Depois de salvas**: mostra só os nomes. As senhas **nunca são mostradas de novo**, nem
 *   escondidas em campo: para trocar uma, o usuário usa "Mudar a senha" e digita a nova.
 */
// Os textos são lidos dentro de ações (toques), e trocar o idioma recria a tela: não há texto velho.
@SuppressLint("LocalContextGetResourceValueCall")
@Composable
fun SetupScreen(
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val store = remember { PairStore(context) }
    val monitor = remember { WifiMonitor(context) }
    val saved = remember { store.load() }

    // O modo é decidido ao entrar: salvar pela primeira vez não troca a tela no meio do fluxo.
    val managing = remember { saved.isComplete }
    var pair by remember { mutableStateOf(saved) }

    // Formulário do primeiro uso. As senhas começam vazias, nunca carregadas do armazenamento.
    var ssid24 by remember { mutableStateOf(saved.ssid24) }
    var pass24 by remember { mutableStateOf("") }
    var ssid5 by remember { mutableStateOf(saved.ssid5) }
    var pass5 by remember { mutableStateOf("") }
    var showPass24 by remember { mutableStateOf(false) }
    var showPass5 by remember { mutableStateOf(false) }

    var error by remember { mutableStateOf<String?>(null) }
    var savedMessage by remember { mutableStateOf<String?>(null) }
    var edit by remember { mutableStateOf<Edit?>(null) }
    val scrollState = rememberScrollState()
    var saveCount by remember { mutableStateOf(0) }

    // Depois de salvar, rola até o fim para o usuário ver a mensagem (e o botão "Continuar").
    // O Android mostra, ao mesmo tempo, a notificação para autorizar as sugestões.
    LaunchedEffect(saveCount) {
        if (saveCount > 0) {
            delay(200) // espera o layout incluir a mensagem antes de rolar
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    /** Nome da rede a que o celular está conectado agora, ou null. */
    fun currentNetworkName(): String? = monitor.current()?.ssid

    /** Texto mostrado depois de enviar as redes ao Android. */
    fun resultText(result: String?, firstUse: Boolean): String =
        if (result != null) {
            context.getString(if (firstUse) R.string.setup_sent_first else R.string.setup_sent, result) +
                " " + context.getString(R.string.setup_accept) +
                (if (firstUse) "" else " " + context.getString(R.string.setup_reconnect))
        } else {
            context.getString(R.string.setup_pending)
        }

    /** Grava a mudança de um nome ou de uma senha. Devolve a mensagem de erro, ou null se deu certo. */
    fun commit(newPair: NetworkPair, what: String, whatLog: String): String? {
        val problem = validatePair(context, newPair)
        if (problem != null) return problem
        if (!store.save(newPair)) return context.getString(R.string.setup_cant_protect)
        pair = newPair
        AppLog.add("Redes atualizadas ($whatLog): ${newPair.ssid24} / ${newPair.ssid5}")
        val result = refreshSuggestions(context)
        savedMessage = "$what. " + resultText(result, firstUse = false)
        saveCount++
        return null
    }

    // imePadding: a tela encolhe quando o teclado abre, e o campo em foco rola para ficar visível.
    Column(
        modifier = modifier
            .imePadding()
            .verticalScroll(scrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.setup_title), style = MaterialTheme.typography.headlineSmall)

        if (managing) {
            Text(
                stringResource(R.string.setup_manage_intro),
                style = MaterialTheme.typography.bodyMedium,
            )
            ManageCard(
                title = stringResource(R.string.setup_net_24),
                ssid = pair.ssid24,
                onChangeName = { edit = Edit(Band.GHZ_24, Field.NAME) },
                onChangePassword = { edit = Edit(Band.GHZ_24, Field.PASSWORD) },
            )
            ManageCard(
                title = stringResource(R.string.setup_net_5),
                ssid = pair.ssid5,
                onChangeName = { edit = Edit(Band.GHZ_5, Field.NAME) },
                onChangePassword = { edit = Edit(Band.GHZ_5, Field.PASSWORD) },
            )
            savedMessage?.let {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                ) {
                    Text(it, modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else {
            Text(
                stringResource(R.string.setup_first_intro),
                style = MaterialTheme.typography.bodyMedium,
            )
            NetworkFields(
                title = stringResource(R.string.setup_net_24),
                ssid = ssid24,
                onSsid = { ssid24 = it },
                pass = pass24,
                onPass = { pass24 = it },
                showPass = showPass24,
                onToggleShow = { showPass24 = !showPass24 },
                onUseCurrent = {
                    val name = currentNetworkName()
                    if (name != null) {
                        ssid24 = name
                        error = null
                    } else {
                        error = context.getString(R.string.setup_cant_read_name)
                    }
                },
            )
            NetworkFields(
                title = stringResource(R.string.setup_net_5),
                ssid = ssid5,
                onSsid = { ssid5 = it },
                pass = pass5,
                onPass = { pass5 = it },
                showPass = showPass5,
                onToggleShow = { showPass5 = !showPass5 },
                onUseCurrent = {
                    val name = currentNetworkName()
                    if (name != null) {
                        ssid5 = name
                        error = null
                    } else {
                        error = context.getString(R.string.setup_cant_read_name)
                    }
                },
            )

            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            Button(
                onClick = {
                    val p = NetworkPair(ssid24.trim(), pass24, ssid5.trim(), pass5)
                    val problem = validatePair(context, p)
                    error = problem
                    if (problem == null) {
                        val stored = store.save(p)
                        if (!stored) {
                            error = context.getString(R.string.setup_cant_protect)
                        } else {
                            AppLog.add("Redes salvas: ${p.ssid24} / ${p.ssid5}")
                            val result = applyInitialPreference(context)
                            savedMessage = context.getString(R.string.setup_saved_prefix, resultText(result, firstUse = true))
                            saveCount++
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(if (savedMessage == null) R.string.setup_save else R.string.setup_save_again)) }
            savedMessage?.let {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(it, style = MaterialTheme.typography.bodyMedium)
                        Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.setup_continue)) }
                    }
                }
            }
        }
        OutlinedButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.back)) }

        // Folga no fim, para o último botão poder subir acima do teclado.
        Spacer(Modifier.height(24.dp))
    }

    // Janela para mudar o nome ou a senha de uma das redes.
    edit?.let { e ->
        val isName = e.field == Field.NAME
        val bandLabel = e.band.localized()
        EditTextDialog(
            title = stringResource(if (isName) R.string.setup_change_name_title else R.string.setup_change_pass_title, bandLabel),
            label = stringResource(if (isName) R.string.setup_new_name else R.string.setup_new_pass),
            initial = if (isName) (if (e.band == Band.GHZ_24) pair.ssid24 else pair.ssid5) else "",
            secret = !isName,
            onUseCurrent = if (isName) ({ currentNetworkName() }) else null,
            onConfirm = { value ->
                val newPair = when {
                    e.band == Band.GHZ_24 && isName -> pair.copy(ssid24 = value)
                    e.band == Band.GHZ_24 -> pair.copy(pass24 = value)
                    isName -> pair.copy(ssid5 = value)
                    else -> pair.copy(pass5 = value)
                }
                val what = context.getString(
                    if (isName) R.string.setup_name_updated else R.string.setup_pass_updated, bandLabel
                )
                val whatLog = (if (isName) "Nome da rede de " else "Senha da rede de ") + e.band.label +
                    (if (isName) " atualizado" else " atualizada")
                val problem = commit(newPair, what, whatLog)
                if (problem == null) edit = null
                problem
            },
            onDismiss = { edit = null },
        )
    }
}

/** Cartão de uma rede já salva: o nome, a senha oculta e os botões para mudar cada um. */
@Composable
private fun ManageCard(
    title: String,
    ssid: String,
    onChangeName: () -> Unit,
    onChangePassword: () -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.setup_name_label, ssid), style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(R.string.setup_pass_hidden), style = MaterialTheme.typography.bodyMedium)
            Button(onClick = onChangeName, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.setup_btn_change_name)) }
            Button(onClick = onChangePassword, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.setup_btn_change_pass)) }
        }
    }
}

/**
 * Janela com um campo de texto. [onConfirm] devolve a mensagem de erro, ou null se salvou
 * (então a janela é fechada por quem chamou). Para senha, o texto digitado fica escondido e o
 * botão "Mostrar" revela apenas o que foi digitado agora, nunca a senha salva.
 */
@Composable
private fun EditTextDialog(
    title: String,
    label: String,
    initial: String,
    secret: Boolean,
    onUseCurrent: (() -> String?)?,
    onConfirm: (String) -> String?,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    var show by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val noNameMsg = stringResource(R.string.setup_cant_read_name)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        error = null
                    },
                    label = { Text(label) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    visualTransformation = if (secret && !show) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardOptions = if (secret) KeyboardOptions(keyboardType = KeyboardType.Password) else KeyboardOptions.Default,
                    trailingIcon = {
                        if (secret) {
                            TextButton(onClick = { show = !show }) { Text(stringResource(if (show) R.string.setup_hide else R.string.setup_show)) }
                        } else if (onUseCurrent != null) {
                            TextButton(onClick = {
                                val name = onUseCurrent()
                                if (name != null) {
                                    text = name
                                    error = null
                                } else {
                                    error = noNameMsg
                                }
                            }) { Text(stringResource(R.string.setup_use_current)) }
                        }
                    },
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(onClick = {
                // Senha: não remove espaços. Nome: remove os das pontas.
                val problem = onConfirm(if (secret) text else text.trim())
                if (problem != null) error = problem
            }) { Text(stringResource(R.string.setup_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.setup_cancel)) } },
    )
}

/** Um cartão com o nome e a senha de uma rede (formulário do primeiro uso). */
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
                label = { Text(stringResource(R.string.setup_field_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                trailingIcon = {
                    TextButton(onClick = onUseCurrent) { Text(stringResource(R.string.setup_use_current)) }
                },
            )
            OutlinedTextField(
                value = pass,
                onValueChange = onPass,
                label = { Text(stringResource(R.string.setup_field_pass)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    TextButton(onClick = onToggleShow) { Text(stringResource(if (showPass) R.string.setup_hide else R.string.setup_show)) }
                },
            )
        }
    }
}
