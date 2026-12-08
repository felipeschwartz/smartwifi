package top.felipeschwartz.smartwifi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Confere os textos dos dois idiomas no computador (sem aparelho): mesmas chaves, mesmos marcadores
 * (%1$s, %2$d...), formatos válidos e nenhuma referência a texto que não existe.
 */
class ResourcesTest {
    private val resDir: File = File(System.getProperty("smartwifi.res") ?: "src/main/res")
    private val srcDir: File = File(resDir, "../java")

    private fun load(name: String): Map<String, String> {
        val xml = File(resDir, name).readText()
        return Regex("""<string name="([^"]+)"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(xml).associate { it.groupValues[1] to it.groupValues[2] }
    }

    private val en get() = load("values/strings.xml")
    private val pt get() = load("values-pt-rBR/strings.xml")
    private val placeholder = Regex("""%\d\$[sd]""")

    @Test
    fun bothLanguagesHaveTheSameKeys() {
        assertTrue("pasta de recursos não encontrada: ${resDir.absolutePath}", en.isNotEmpty())
        assertEquals(en.keys.sorted(), pt.keys.sorted())
    }

    @Test
    fun bothLanguagesUseTheSamePlaceholders() {
        for ((k, v) in en) {
            val a = placeholder.findAll(v).map { it.value }.sorted().toList()
            val b = placeholder.findAll(pt.getValue(k)).map { it.value }.sorted().toList()
            assertEquals("marcadores diferentes em $k", a, b)
        }
    }

    @Test
    fun everyStringIsAValidFormat() {
        for ((lang, map) in listOf("en" to en, "pt" to pt)) {
            for ((k, raw) in map) {
                val text = raw.replace("\\'", "'").replace("\\\"", "\"").replace("\\n", "\n")
                    .replace("&amp;", "&").replace("&lt;", "<")
                val args = (1..9).map { i ->
                    val spec = placeholder.findAll(text).map { it.value }.firstOrNull { it.startsWith("%$i$") }
                    if (spec?.endsWith("d") == true) 1 else "x"
                }.toTypedArray()
                try {
                    String.format(text, *args)
                } catch (e: Exception) {
                    throw AssertionError("formato inválido em $lang/$k: ${e.message}")
                }
            }
        }
    }

    @Test
    fun noStringIsEmpty() {
        for ((k, v) in en) assertTrue("vazio em en/$k", v.isNotBlank())
        for ((k, v) in pt) assertTrue("vazio em pt/$k", v.isNotBlank())
    }

    @Test
    fun everyReferencedStringExists() {
        val keys = en.keys
        val files = srcDir.walkTopDown().filter { it.extension == "kt" }.toList()
        assertTrue("fontes não encontradas em ${srcDir.absolutePath}", files.isNotEmpty())
        val text = files.joinToString("\n") { it.readText() }
        val used = Regex("""R\.string\.(\w+)""").findAll(text).map { it.groupValues[1] }.toSet() +
            // Chaves de Msg(...) e das mensagens do analisador, que viram texto só na tela.
            Regex(""""((?:an|limit|sres|param)_\w+)"""").findAll(text).map { it.groupValues[1] }.toSet()
        val missing = used.filter { it !in keys }
        assertTrue("textos usados e não definidos: $missing", missing.isEmpty())
    }
}
