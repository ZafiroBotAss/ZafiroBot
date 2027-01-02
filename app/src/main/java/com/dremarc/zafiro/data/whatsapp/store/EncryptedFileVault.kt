package com.dremarc.zafiro.data.whatsapp.store

import android.content.Context
import androidx.security.crypto.EncryptedFile
import androidx.security.crypto.MasterKey
import java.io.File

/**
 * Un solo archivo cifrado (AES-256 GCM, clave en el Keystore del teléfono) en la carpeta sin copia de seguridad.
 * Si no se puede descifrar (clave perdida o archivo roto) se borra y se empieza de cero: nunca se deja en claro.
 */
internal class EncryptedFileVault(private val context: Context) : MessageVault {
    private val file get() = File(context.noBackupFilesDir, FILE_NAME)

    private val masterKey by lazy {
        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
    }

    private fun encrypted(target: File) = EncryptedFile.Builder(
        context,
        target,
        masterKey,
        EncryptedFile.FileEncryptionScheme.AES256_GCM_HKDF_4KB,
    ).build()

    override fun read(): String? {
        val target = file
        if (!target.exists()) return null
        return try {
            encrypted(target).openFileInput().use { it.readBytes().toString(Charsets.UTF_8) }
        } catch (e: Exception) {
            target.delete()
            null
        }
    }

    override fun write(text: String) {
        val target = file
        // EncryptedFile no sobrescribe; además el nombre forma parte del cifrado, así que no se renombra.
        target.delete()
        encrypted(target).openFileOutput().use { it.write(text.toByteArray(Charsets.UTF_8)) }
    }

    override fun delete() {
        file.delete()
    }

    private companion object {
        const val FILE_NAME = "wa_saved.bin"
    }
}
