package top.felipeschwartz.smartwifi.i18n

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/** Idiomas do app. O nome é mostrado no próprio idioma, para quem não lê o atual. */
enum class AppLanguage(val tag: String, val nativeName: String) {
    EN("en", "English"),
    PT_BR("pt-BR", "Português (Brasil)");

    companion object {
        fun fromTag(tag: String?): AppLanguage? = values().firstOrNull { it.tag == tag }

        /** Português do sistema vira PT_BR; qualquer outro idioma vira inglês. */
        fun fromSystem(): AppLanguage =
            if (Locale.getDefault().language == "pt") PT_BR else EN
    }
}

/**
 * Idioma escolhido pelo usuário, guardado no aparelho. O app aplica o idioma envolvendo o contexto
 * da tela e do serviço ([wrap]), sem depender do idioma do sistema.
 *
 * Quem já usava o app antes de existir a escolha de idioma (redes já cadastradas) continua em
 * português do Brasil, que era o único idioma até então.
 */
object LanguageStore {
    private const val PREFS = "smartwifi_lang"
    private const val KEY = "language"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** O idioma que o usuário escolheu (ou, para quem já usava o app, português). Null se ainda não escolheu. */
    fun chosen(context: Context): AppLanguage? {
        AppLanguage.fromTag(prefs(context).getString(KEY, null))?.let { return it }
        val old = context.applicationContext.getSharedPreferences("smartwifi_pair", Context.MODE_PRIVATE)
        val existingUser = old.getBoolean("setupDone", false) || !old.getString("ssid5", null).isNullOrEmpty()
        if (existingUser) {
            save(context, AppLanguage.PT_BR)
            return AppLanguage.PT_BR
        }
        return null
    }

    /** O idioma em uso agora: o escolhido ou, antes da escolha, o do sistema. */
    fun current(context: Context): AppLanguage = chosen(context) ?: AppLanguage.fromSystem()

    fun save(context: Context, language: AppLanguage) {
        prefs(context).edit().putString(KEY, language.tag).apply()
    }

    /** Contexto com os textos do idioma atual do app. Use em `attachBaseContext` e onde houver texto fora de uma tela. */
    fun wrap(base: Context): Context {
        val locale = Locale.forLanguageTag(current(base).tag)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        return base.createConfigurationContext(config)
    }
}
