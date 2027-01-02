package com.dremarc.zafiro.data.whatsapp.store

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Dónde vive el texto guardado. En el teléfono es un archivo cifrado; en las pruebas, memoria. */
interface MessageVault {
    /** El texto guardado, o null si no hay (o no se pudo descifrar). */
    fun read(): String?
    fun write(text: String)
    fun delete()
}

@Serializable
private class Blob(val v: Int = 1, val items: List<Item> = emptyList())

@Serializable
private class Item(val c: String, val s: String, val t: String, val a: Long, val g: Boolean = false)

private val json = Json { ignoreUnknownKeys = true }

/** JSON de los mensajes. Solo lo usa el archivo cifrado: nunca la copia de seguridad ni el registro. */
internal object MessageCodec {
    fun encode(list: List<StoredMessage>): String =
        json.encodeToString(Blob.serializer(), Blob(items = list.map { Item(it.chat, it.sender, it.text, it.at, it.group) }))

    fun decode(text: String): List<StoredMessage> = try {
        json.decodeFromString(Blob.serializer(), text).items.map { StoredMessage(it.c, it.s, it.t, it.a, it.g) }
    } catch (e: Exception) {
        emptyList()
    }
}
