package com.dremarc.zafiro.data.voice

import android.content.Context
import java.text.Normalizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Un papel que el usuario nombra («mi jefe», «mamá») y el nombre que tiene en sus contactos. */
@Serializable
data class Role(val alias: String, val contact: String)

/** Parte pura de los papeles (sin Android): normalizar, añadir, resolver y pasar a JSON. */
object RoleBook {
    const val MAX_ROLES = 20
    const val MAX_LEN = 40

    private val SPACES = Regex("\\s+")
    private val MARKS = Regex("\\p{Mn}+")
    private val ARTICLES = setOf("mi", "mis", "el", "la")
    private val json = Json { ignoreUnknownKeys = true }

    private fun tidy(text: String) = text.trim().replace(SPACES, " ")

    /** Clave de un alias o de lo dicho: sin mayúsculas ni tildes, sin «mi», «mis», «el», «la» delante. */
    fun key(text: String): String {
        var words = Normalizer.normalize(tidy(text).lowercase(), Normalizer.Form.NFD)
            .replace(MARKS, "").split(' ').filter { it.isNotEmpty() }
        while (words.size > 1 && words.first() in ARTICLES) words = words.drop(1)
        return words.joinToString(" ")
    }

    /** Papel limpio, o null si no sirve (vacío, largo, sin letras). */
    fun clean(alias: String, contact: String): Role? {
        val a = tidy(alias)
        val c = tidy(contact)
        if (a.length !in 1..MAX_LEN || c.length !in 1..MAX_LEN) return null
        if (!a.any(Char::isLetter) || !c.any(Char::isLetter)) return null
        if (key(a).isEmpty() || key(a) in ARTICLES) return null
        return Role(a, c)
    }

    /** Añade o reemplaza (mismo alias sin mayúsculas ni tildes). Devuelve la lista igual si no sirve o no cabe. */
    fun add(list: List<Role>, alias: String, contact: String): List<Role>? {
        val role = clean(alias, contact) ?: return null
        val k = key(role.alias)
        val rest = list.filterNot { key(it.alias) == k }
        if (rest.size >= MAX_ROLES) return null
        return rest + role
    }

    fun remove(list: List<Role>, alias: String): List<Role> {
        val k = key(alias)
        return list.filterNot { key(it.alias) == k }
    }

    fun resolve(list: List<Role>, slot: String): String? {
        val k = key(slot)
        if (k.isEmpty()) return null
        return list.firstOrNull { key(it.alias) == k }?.contact
    }

    fun encode(list: List<Role>): String = json.encodeToString(list)

    /** Lee el JSON guardado ignorando basura: entradas inválidas, repetidas o de más. */
    fun decode(text: String?): List<Role> {
        val raw = text?.let { runCatching { json.decodeFromString<List<Role>>(it) }.getOrNull() }.orEmpty()
        var out = emptyList<Role>()
        for (r in raw) out = add(out, r.alias, r.contact) ?: out
        return out
    }
}

/** Papeles guardados solo en el teléfono (nunca se registran ni se envían). Una sola instancia. */
class RoleStore private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _roles = MutableStateFlow(RoleBook.decode(prefs.getString(KEY_ROLES, null)))
    val roles: StateFlow<List<Role>> = _roles.asStateFlow()

    @Synchronized
    fun add(alias: String, contact: String): Boolean {
        val next = RoleBook.add(_roles.value, alias, contact) ?: return false
        set(next)
        return true
    }

    @Synchronized
    fun remove(alias: String) {
        set(RoleBook.remove(_roles.value, alias))
    }

    fun resolve(slot: String): String? = RoleBook.resolve(_roles.value, slot)

    private fun set(list: List<Role>) {
        prefs.edit().putString(KEY_ROLES, RoleBook.encode(list)).apply()
        _roles.value = list
    }

    companion object {
        private const val PREFS = "zafiro_roles"
        private const val KEY_ROLES = "roles"

        @Volatile private var instance: RoleStore? = null

        fun get(context: Context): RoleStore =
            instance ?: synchronized(this) { instance ?: RoleStore(context.applicationContext).also { instance = it } }
    }
}
