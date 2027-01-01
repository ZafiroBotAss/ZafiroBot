package com.dremarc.zafiro.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ResolvedContact(val name: String, val number: String)

/** Busca contactos por nombre solo si el usuario concedió READ_CONTACTS; nada sale del teléfono. */
class ContactResolver(private val context: Context) {

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    /** Nombres de los contactos con teléfono, sin repetir; vacío sin permiso. Solo para corregir un nombre por sonido. */
    suspend fun names(): List<String> {
        if (!hasPermission()) return emptyList()
        return withContext(Dispatchers.IO) {
            runCatching {
                val found = LinkedHashSet<String>()
                context.contentResolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    while (cursor.moveToNext() && found.size < MAX_ROWS) {
                        cursor.getString(0)?.takeIf { it.isNotBlank() }?.let(found::add)
                    }
                }
                found.toList()
            }.getOrDefault(emptyList())
        }
    }

    suspend fun find(query: String): ResolvedContact? {
        if (!hasPermission() || query.isBlank()) return null
        return withContext(Dispatchers.IO) {
            runCatching { search(query.trim()) }.getOrNull()
        }
    }

    private fun search(query: String): ResolvedContact? {
        val wanted = fold(query)
        val rows = mutableListOf<ResolvedContact>()
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
            ),
            null,
            null,
            null,
        )?.use { cursor ->
            while (cursor.moveToNext() && rows.size < MAX_ROWS) {
                val name = cursor.getString(0).orEmpty()
                val number = cursor.getString(1).orEmpty()
                if (name.isNotBlank() && number.isNotBlank()) rows += ResolvedContact(name, number)
            }
        }
        return aliases(wanted).firstNotNullOfOrNull { pick(rows, it) }
    }

    internal companion object {
        private const val MAX_ROWS = 20_000
        private val owner = Regex("^(?:a )?(?:mi|my) ")
        private val families = listOf(
            listOf("mama", "madre", "mami", "viejita", "ma"),
            listOf("papa", "padre", "papi", "viejo", "pa"),
        )

        fun aliases(wantedFolded: String): List<String> {
            val name = wantedFolded.replace(owner, "").trim()
            val family = families.firstOrNull { name in it } ?: return listOf(name)
            return listOf(name) + family.filter { it != name }
        }

        /** Exacto antes que prefijo antes que contenido; el primero de cada grupo. */
        fun pick(rows: List<ResolvedContact>, wantedFolded: String): ResolvedContact? {
            val scored = rows.map { it to fold(it.name) }
            return scored.firstOrNull { it.second == wantedFolded }?.first
                ?: scored.firstOrNull { (wantedFolded.length > 2 && it.second.startsWith(wantedFolded)) || it.second.split(' ').any { w -> w == wantedFolded } }?.first
                ?: scored.firstOrNull { wantedFolded.length > 2 && wantedFolded in it.second }?.first
        }
    }
}
