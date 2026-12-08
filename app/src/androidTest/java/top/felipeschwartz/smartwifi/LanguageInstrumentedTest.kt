package top.felipeschwartz.smartwifi

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import top.felipeschwartz.smartwifi.analysis.Msg
import top.felipeschwartz.smartwifi.i18n.AppLanguage
import top.felipeschwartz.smartwifi.i18n.LanguageStore
import top.felipeschwartz.smartwifi.ui.resolve

/** Troca de idioma no aparelho: gravação da escolha, textos de cada idioma e textos com argumentos. */
@RunWith(AndroidJUnit4::class)
class LanguageInstrumentedTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun cleanSlate() {
        for (name in listOf("smartwifi_pair", "smartwifi_lang")) {
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    @Test
    fun noChoiceYetOnAFreshInstall() {
        assertNull(LanguageStore.chosen(context))
    }

    @Test
    fun existingUsersStayInPortugueseWithoutBeingAsked() {
        context.getSharedPreferences("smartwifi_pair", Context.MODE_PRIVATE).edit()
            .putBoolean("setupDone", true).commit()
        assertEquals(AppLanguage.PT_BR, LanguageStore.chosen(context))
    }

    @Test
    fun chosenLanguageChangesTheTexts() {
        LanguageStore.save(context, AppLanguage.PT_BR)
        assertEquals("Voltar", LanguageStore.wrap(context).getString(R.string.back))
        LanguageStore.save(context, AppLanguage.EN)
        assertEquals("Back", LanguageStore.wrap(context).getString(R.string.back))
    }

    @Test
    fun automaticFollowsTheDeviceLanguageAndNeverStaysAuto() {
        LanguageStore.save(context, AppLanguage.AUTO)
        assertEquals(AppLanguage.AUTO, LanguageStore.chosen(context))
        val current = LanguageStore.current(context)
        assertTrue(current == AppLanguage.EN || current == AppLanguage.PT_BR)
        assertEquals(AppLanguage.fromSystem(), current)
    }

    @Test
    fun analyzerMessagesResolveWithTheirArgumentsInBothLanguages() {
        for (language in listOf(AppLanguage.EN, AppLanguage.PT_BR)) {
            LanguageStore.save(context, language)
            val ctx = LanguageStore.wrap(context)
            val node = Msg("an_node_reason", 8, 9, "aa:bb:cc:dd:ee:01", 12).resolve(ctx)
            assertTrue(node, "aa:bb:cc:dd:ee:01" in node && "12%" in node && "8" in node)
            val burst = Msg(
                "an_burst_reason", 2, Msg("band_24"), 6, 7, "22:00", "22:40", "03/12",
            ).resolve(ctx)
            assertTrue(burst, "22:40" in burst && "03/12" in burst)
        }
    }

    @Test
    fun unknownMessageKeyIsShownAsTheKeyInsteadOfCrashing() {
        assertEquals("nao_existe", Msg("nao_existe").resolve(context))
    }
}
