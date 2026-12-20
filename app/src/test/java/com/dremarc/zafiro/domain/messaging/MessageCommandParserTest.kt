package com.dremarc.zafiro.domain.messaging

import org.junit.Assert.assertEquals
import org.junit.Test

class MessageCommandParserTest {

    private val parser = MessageCommandParser(
        contacts = mapOf("Ana" to "111111", "José María" to "222222"),
        defaultRecipientId = "999999",
    )

    @Test
    fun dileAQue() {
        assertEquals(
            ParsedMessage.Ready("111111", "Ana", "llego tarde"),
            parser.parse("Dile a ana que llego tarde"),
        )
    }

    @Test
    fun enviarAConDosPuntos() {
        assertEquals(
            ParsedMessage.Ready("111111", "Ana", "nos vemos: a las 5"),
            parser.parse("enviar a Ana: nos vemos: a las 5"),
        )
    }

    @Test
    fun nameMatchIgnoresAccentsAndCase() {
        assertEquals(
            ParsedMessage.Ready("222222", "José María", "hola"),
            parser.parse("dile a jose maria que hola"),
        )
    }

    @Test
    fun plainTextGoesToDefault() {
        assertEquals(
            ParsedMessage.Ready("999999", null, "compra pan y leche"),
            parser.parse("  compra pan y leche "),
        )
    }

    @Test
    fun unknownNameIsReported() {
        assertEquals(ParsedMessage.UnknownRecipient("Pedro"), parser.parse("dile a Pedro que hola"))
    }

    @Test
    fun rawChatIdIsAccepted() {
        assertEquals(
            ParsedMessage.Ready("-100123456", null, "hola"),
            parser.parse("enviar a -100123456: hola"),
        )
    }

    @Test
    fun emptyInputsAreEmpty() {
        assertEquals(ParsedMessage.Empty, parser.parse("   "))
    }

    @Test
    fun missingDefaultRecipient() {
        val noDefault = MessageCommandParser(emptyMap(), "")
        assertEquals(ParsedMessage.NoDefaultRecipient, noDefault.parse("hola"))
    }

    @Test
    fun contactBookRoundTrip() {
        val raw = "ana=111\n\nmalformed\n=5\nluis = 222 "
        val parsed = ContactBook.parse(raw)
        assertEquals(mapOf("ana" to "111", "luis" to "222"), parsed)
        assertEquals(parsed, ContactBook.parse(ContactBook.encode(parsed)))
    }
}

class MessageCommandParserMalformedTest {
    private val parser = MessageCommandParser(mapOf("Ana" to "111111"), "999999")

    @Test fun commaSeparator() =
        assertEquals(ParsedMessage.Ready("111111", "Ana", "llego tarde"), parser.parse("dile a Ana, llego tarde"))

    @Test fun commaThenQue() =
        assertEquals(ParsedMessage.Ready("111111", "Ana", "llego tarde"), parser.parse("dile a Ana, que llego tarde"))

    @Test fun accentedVerbs() {
        assertEquals(ParsedMessage.Ready("111111", "Ana", "hola"), parser.parse("Mándale a Ana que hola"))
        assertEquals(ParsedMessage.Ready("111111", "Ana", "hola"), parser.parse("escríbele a ana: hola"))
        assertEquals(ParsedMessage.Ready("111111", "Ana", "hola"), parser.parse("manda a Ana que hola"))
    }

    @Test fun malformedIsNotSentToDefault() {
        assertEquals(ParsedMessage.Empty, parser.parse("dile a Ana llego tarde"))
        assertEquals(ParsedMessage.Empty, parser.parse("dile a Ana:"))
        assertEquals(ParsedMessage.Empty, parser.parse("mándale a Ana"))
    }
}
