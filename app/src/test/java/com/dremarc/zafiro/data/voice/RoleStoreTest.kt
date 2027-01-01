package com.dremarc.zafiro.data.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoleStoreTest {

    private fun book(vararg pairs: Pair<String, String>): List<Role> {
        var list = emptyList<Role>()
        for ((a, c) in pairs) list = RoleBook.add(list, a, c)!!
        return list
    }

    @Test
    fun resolvesIgnoringCaseArticlesAndAccents() {
        val list = book("jefe" to "Ana Prueba", "mamá" to "Mamá Prueba")
        assertEquals("Ana Prueba", RoleBook.resolve(list, "mi jefe"))
        assertEquals("Ana Prueba", RoleBook.resolve(list, "Jefe"))
        assertEquals("Ana Prueba", RoleBook.resolve(list, "JEFE"))
        assertEquals("Ana Prueba", RoleBook.resolve(list, "el  jefe"))
        assertEquals("Mamá Prueba", RoleBook.resolve(list, "mama"))
        assertEquals("Mamá Prueba", RoleBook.resolve(list, "mi MAMÁ"))
        assertNull(RoleBook.resolve(list, "mi novia"))
        assertNull(RoleBook.resolve(list, ""))
    }

    @Test
    fun aliasWithArticleMatchesBareSlot() {
        val list = book("mi novia" to "Lu Prueba")
        assertEquals("Lu Prueba", RoleBook.resolve(list, "novia"))
        assertEquals("Lu Prueba", RoleBook.resolve(list, "la novia"))
    }

    @Test
    fun sameAliasReplaces() {
        val list = book("jefe" to "Uno", "Mi Jefe" to "Dos")
        assertEquals(1, list.size)
        assertEquals("Dos", RoleBook.resolve(list, "jefe"))
    }

    @Test
    fun capsAtTwenty() {
        var list = emptyList<Role>()
        for (i in 1..20) list = RoleBook.add(list, "rol ${'a' + i}", "Nombre")!!
        assertEquals(20, list.size)
        assertNull(RoleBook.add(list, "otro", "Nombre"))
        // Reemplazar uno existente sí cabe.
        assertEquals(20, RoleBook.add(list, "ROL ${'a' + 1}", "Nuevo")!!.size)
    }

    @Test
    fun invalidInputRejected() {
        assertNull(RoleBook.add(emptyList(), "  ", "Ana"))
        assertNull(RoleBook.add(emptyList(), "jefe", ""))
        assertNull(RoleBook.add(emptyList(), "123", "Ana"))
        assertNull(RoleBook.add(emptyList(), "jefe", "555"))
        assertNull(RoleBook.add(emptyList(), "a".repeat(41), "Ana"))
        assertNull(RoleBook.add(emptyList(), "jefe", "b".repeat(41)))
        assertNull(RoleBook.add(emptyList(), "mi", "Ana"))
        assertEquals(Role("jefe grande", "Ana Prueba"), RoleBook.clean("  jefe   grande ", " Ana  Prueba "))
    }

    @Test
    fun removeIsCaseAndAccentInsensitive() {
        val list = book("mamá" to "Mamá Prueba", "jefe" to "Ana")
        assertEquals(listOf("jefe"), RoleBook.remove(list, "MAMA").map { it.alias })
    }

    @Test
    fun jsonRoundtripIgnoresJunk() {
        val list = book("jefe" to "Ana", "mamá" to "Mamá Prueba")
        assertEquals(list, RoleBook.decode(RoleBook.encode(list)))
        assertTrue(RoleBook.decode(null).isEmpty())
        assertTrue(RoleBook.decode("no es json").isEmpty())
        val junk = """[{"alias":"jefe","contact":"Ana","extra":1},{"alias":"","contact":"X"},{"alias":"Jefe","contact":"Bea"},{"alias":"99","contact":"Y"}]"""
        assertEquals(listOf(Role("Jefe", "Bea")), RoleBook.decode(junk))
    }
}
