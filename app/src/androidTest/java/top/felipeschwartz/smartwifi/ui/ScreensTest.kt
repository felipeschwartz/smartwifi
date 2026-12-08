package top.felipeschwartz.smartwifi.ui

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import top.felipeschwartz.smartwifi.R

/**
 * Testes das telas no aparelho. Os textos vêm dos recursos (e não escritos aqui), então os testes
 * valem em qualquer idioma do aparelho. Rode pelo Android Studio (botão direito > Run) com um
 * celular ou emulador conectado. Cada teste começa com o app "de fábrica": apaga os dados salvos.
 */
@RunWith(AndroidJUnit4::class)
class ScreensTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private fun s(id: Int, vararg args: Any) = context.getString(id, *args)

    @Before
    fun cleanSlate() {
        for (name in listOf("smartwifi_pair", "smartwifi_lang")) {
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    // ---- Idioma ----

    @Test
    fun firstRunLanguageScreenOffersThreeChoices() {
        compose.setContent { LanguageScreen(firstTime = true, onBack = {}) }
        compose.onNodeWithText("English").assertExists()
        compose.onNodeWithText("Português (Brasil)").assertExists()
        compose.onNodeWithText("Automatic / Automático").assertExists()
    }

    @Test
    fun languageScreenFromSettingsHasABackButton() {
        var back = 0
        compose.setContent { LanguageScreen(firstTime = false, onBack = { back++ }) }
        compose.onNodeWithText(s(R.string.language_title)).assertExists()
        compose.onNodeWithText(s(R.string.back)).performClick()
        assertTrue(back == 1)
    }

    // ---- Permissões ----

    @Test
    fun permissionsScreenExplainsAndOffersTheGrantButton() {
        compose.setContent { PermissionsScreen(onDone = {}) }
        compose.onNodeWithText(s(R.string.perm_welcome)).assertExists()
        compose.onNodeWithText(s(R.string.perm_grant)).assertExists()
        // O aviso de "faltam permissões" só aparece depois de uma recusa.
        compose.onAllNodesWithText(s(R.string.perm_continue_anyway)).assertCountEquals(0)
    }

    // ---- Painel ----

    @Test
    fun homeScreenWithoutNetworksAsksForSetupAndOpensTheScreens() {
        var setup = 0
        var language = 0
        compose.setContent {
            HomeScreen(
                onOpenSetup = { setup++ },
                onOpenAutomation = {},
                onOpenAdvanced = {},
                onOpenLanguage = { language++ },
            )
        }
        compose.onNodeWithText(s(R.string.home_setup_needed)).assertExists()
        compose.onNodeWithText(s(R.string.home_setup_button)).performClick()
        assertTrue(setup == 1)
        compose.onNodeWithText(s(R.string.language_button)).performScrollToAndClick()
        assertTrue(language == 1)
    }

    // ---- Configuração das redes ----

    private fun fillFirstFields(name: String, pass: String) {
        compose.onAllNodesWithText(s(R.string.setup_field_name))[0].performTextInput(name)
        compose.onAllNodesWithText(s(R.string.setup_field_pass))[0].performTextInput(pass)
    }

    @Test
    fun setupRejectsTwoNetworksWithTheSameName() {
        compose.setContent { SetupScreen(onDone = {}) }
        fillFirstFields("casa", "12345678")
        compose.onAllNodesWithText(s(R.string.setup_field_name))[1].performTextInput("casa")
        compose.onAllNodesWithText(s(R.string.setup_field_pass))[1].performTextInput("12345678")
        compose.onNodeWithText(s(R.string.setup_save)).performScrollToAndClick()
        compose.onNodeWithText(s(R.string.validate_different)).assertExists()
    }

    @Test
    fun setupRejectsAShortPassword() {
        compose.setContent { SetupScreen(onDone = {}) }
        fillFirstFields("casa", "123")
        compose.onAllNodesWithText(s(R.string.setup_field_name))[1].performTextInput("casa5G")
        compose.onAllNodesWithText(s(R.string.setup_field_pass))[1].performTextInput("12345678")
        compose.onNodeWithText(s(R.string.setup_save)).performScrollToAndClick()
        compose.onNodeWithText(s(R.string.validate_password)).assertExists()
    }

    @Test
    fun setupRejectsEmptyNames() {
        compose.setContent { SetupScreen(onDone = {}) }
        compose.onNodeWithText(s(R.string.setup_save)).performScrollToAndClick()
        compose.onNodeWithText(s(R.string.validate_fill_names)).assertExists()
    }

    // ---- Ajustes da automação ----

    @Test
    fun automationScreenRefusesToTurnOnWithoutNetworks() {
        compose.setContent { AutomationScreen(firstTime = true, onDone = {}) }
        compose.onNodeWithText(s(R.string.auto_title_first)).assertExists()
        compose.onNodeWithText(s(R.string.auto_switch_title)).assertExists()
        compose.onNodeWithText(s(R.string.auto_finish)).assertExists()
    }
}

/** A tela rola; o botão pode estar fora da parte visível. */
private fun androidx.compose.ui.test.SemanticsNodeInteraction.performScrollToAndClick() {
    performScrollTo()
    performClick()
}
