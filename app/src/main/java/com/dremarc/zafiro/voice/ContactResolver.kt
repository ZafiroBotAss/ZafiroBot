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
        return pick(rows, wanted)
    }

    internal companion object {
        private const val MAX_ROWS = 20_000

        /** Exacto antes que prefijo antes que contenido; el primero de cada grupo. */
        fun pick(rows: List<ResolvedContact>, wantedFolded: String): ResolvedContact? {
            val scored = rows.map { it to fold(it.name) }
            return scored.firstOrNull { it.second == wantedFolded }?.first
                ?: scored.firstOrNull { it.second.startsWith(wantedFolded) || it.second.split(' ').any { w -> w == wantedFolded } }?.first
                ?: scored.firstOrNull { wantedFolded in it.second }?.first
        }
    }
}
