package com.dremarc.zafiro.i18n

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class I18nTest {

    @After
    fun reset() = I18n.use(I18n.BASE, emptyMap())

    @Test
    fun translatesAndFallsBackToSpanish() {
        I18n.use("en", mapOf("Hola {0} y {1}" to "Hi {1} and {0}"))
        assertEquals("Hi {0} and Ana", tr("Hola {0} y {1}", "Ana", "{0}"))
        assertEquals("Sin traducir", tr("Sin traducir"))
    }

    @Test
    fun validatesCodesAndIndex() {
        assertTrue(isLanguageCode("pt-BR"))
        assertFalse(isLanguageCode("../x"))
        assertEquals(listOf(Language("en", "English")), parseIndex("""[{"code":"en","name":"English"},{"code":"/","name":"x"}]"""))
    }

    /** Los paquetes publicados deben cubrir todos los textos escritos dentro de tr(). */
    @Test
    fun packsCoverEveryLiteralKey() {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "lang").isDirectory }
        // tr( puede ir en otra línea, y su texto puede ser varios literales concatenados.
        val call = Regex("""\btr\(\s*((?:"(?:[^"\\]|\\.)*"\s*\+?\s*)+)""")
        val literal = Regex(""""((?:[^"\\]|\\.)*)"""")
        val keys = File(root, "app/src/main/java").walk().filter { it.extension == "kt" }
            .flatMap { file ->
                call.findAll(file.readText()).map { c ->
                    literal.findAll(c.groupValues[1]).joinToString("") { it.groupValues[1] }
                }
            }
            .map { it.replace("\\n", "\n").replace("\\\"", "\"") }
            .filter { it.isNotBlank() }
            .toSet()
        for (code in listOf("en", "pt", "fr")) {
            val pack = parsePack(File(root, "lang/$code.json").readText())
            assertEquals("faltan en $code", emptySet<String>(), keys - pack.keys)
        }
    }
}
