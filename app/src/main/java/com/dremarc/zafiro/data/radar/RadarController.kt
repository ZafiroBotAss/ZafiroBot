package com.dremarc.zafiro.data.radar

import com.dremarc.zafiro.i18n.I18n
import com.dremarc.zafiro.i18n.tr
import android.content.Context
import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.ChatException
import com.dremarc.zafiro.domain.model.StreamEvent
import com.dremarc.zafiro.domain.repository.AssistantRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.time.ZonedDateTime
import java.util.UUID

data class RadarStatus(
    val loadingBriefing: Boolean = false,
    val loadingItems: Boolean = false,
    val message: String? = null,
)

/** Estado del Radar: APIs gratis para el resumen, Claude solo cuando el usuario pide pendientes. */
class RadarController(
    private val context: Context,
    private val httpClient: OkHttpClient,
    private val claudeCode: () -> AssistantRepository,
) {
    private val prefs = context.getSharedPreferences("radar", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _data = MutableStateFlow(load())
    val data: StateFlow<RadarData> = _data.asStateFlow()

    private val _status = MutableStateFlow(RadarStatus())
    val status: StateFlow<RadarStatus> = _status.asStateFlow()

    init {
        rescheduleAfterRename()
    }

    /** Al cambiar el paquete en la 1.7.0, los avisos ya programados apuntan a clases que no existen. */
    private fun rescheduleAfterRename() {
        if (prefs.getBoolean(KEY_RESCHEDULED, false)) return
        val current = _data.value
        current.reminders.forEach { RadarScheduler.scheduleReminder(context, it) }
        if (current.dailyEnabled) {
            RadarScheduler.scheduleDaily(context, true, nextAt(current.dailyHour, ZonedDateTime.now()))
        }
        prefs.edit().putBoolean(KEY_RESCHEDULED, true).apply()
    }

    fun refreshBriefing() {
        if (_status.value.loadingBriefing) return
        scope.launch { updateBriefing() }
    }

    /** Cada fuente falla por separado: se muestra lo que sí respondió. */
    suspend fun updateBriefing(): Briefing = withContext(Dispatchers.IO) {
        _status.update { it.copy(loadingBriefing = true) }
        try {
            val city = _data.value.city
            coroutineScope {
                val weather = async { attempt { weather(city) } }
                val dollar = async { attempt { parseDollar(get("https://open.er-api.com/v6/latest/USD")) } }
                val holiday = async { attempt { parseHoliday(get("https://date.nager.at/api/v3/NextPublicHolidays/PE")) } }
                val briefing = Briefing(city, weather.await(), dollar.await(), holiday.await(), System.currentTimeMillis())
                save { it.copy(briefing = briefing) }
                briefing
            }
        } finally {
            _status.update { it.copy(loadingBriefing = false) }
        }
    }

    /** Usa el plan de Claude (modelo ligero) y solo lectura de Google. */
    fun refreshItems() {
        if (_status.value.loadingItems) return
        _status.update { it.copy(loadingItems = true, message = null) }
        scope.launch {
            val message = try {
                val settings = AppSettings(model = RADAR_MODEL, systemPrompt = "$RADAR_PROMPT Escribe title y detail en el idioma \"${I18n.language}\".", googleEnabled = true)
                val answer = StringBuilder()
                claudeCode().streamReply(settings, emptyList(), "Revisa mis pendientes.", emptyList())
                    .collect { if (it is StreamEvent.TextDelta) answer.append(it.text) }
                val items = parseRadar(answer.toString())
                if (items == null) {
                    answer.toString().takeLast(300).ifBlank { tr("Claude no devolvió pendientes.") }
                } else {
                    save { it.copy(items = items, itemsAt = System.currentTimeMillis()) }
                    if (items.isEmpty()) tr("No hay pendientes.") else null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ChatException) {
                e.error.userMessage
            } catch (e: Exception) {
                tr("No se pudo revisar: {0}", e.message)
            }
            _status.update { it.copy(loadingItems = false, message = message) }
        }
    }

    fun dismiss(item: RadarItem) = save { it.copy(items = it.items - item) }

    fun setCity(city: String) {
        if (city.isBlank()) return
        save { it.copy(city = city.trim(), briefing = null) }
        refreshBriefing()
    }

    fun addReminder(text: String, at: Long) {
        val reminder = Reminder(UUID.randomUUID().toString(), text.trim().take(200), at)
        save { data -> data.copy(reminders = (data.reminders + reminder).sortedBy { it.at }) }
        RadarScheduler.scheduleReminder(context, reminder)
    }

    fun removeReminder(id: String) {
        RadarScheduler.cancelReminder(context, id)
        forgetReminder(id)
    }

    fun forgetReminder(id: String) = save { data -> data.copy(reminders = data.reminders.filterNot { it.id == id }) }

    fun setDaily(enabled: Boolean, hour: Int = _data.value.dailyHour) {
        save { it.copy(dailyEnabled = enabled, dailyHour = hour) }
        RadarScheduler.scheduleDaily(context, enabled, nextAt(hour, ZonedDateTime.now()))
    }

    private fun weather(city: String): String {
        val search = "https://geocoding-api.open-meteo.com/v1/search".toHttpUrl().newBuilder()
            .addQueryParameter("name", city)
            .addQueryParameter("count", "1")
            .addQueryParameter("language", "es")
            .build().toString()
        val place = json.parseToJsonElement(get(search)).jsonObject["results"]?.jsonArray?.firstOrNull()?.jsonObject
            ?: throw IOException(tr("ciudad no encontrada"))
        val latitude = place.getValue("latitude").jsonPrimitive.content
        val longitude = place.getValue("longitude").jsonPrimitive.content
        return parseWeather(
            get(
                "https://api.open-meteo.com/v1/forecast?latitude=$latitude&longitude=$longitude" +
                    "&current=temperature_2m,weather_code" +
                    "&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
                    "&timezone=auto&forecast_days=1",
            ),
        )
    }

    private fun get(url: String): String =
        httpClient.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            response.body?.string() ?: throw IOException("respuesta vacía")
        }

    private inline fun <T> attempt(block: () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private fun load(): RadarData =
        prefs.getString(KEY, null)?.let { runCatching { json.decodeFromString<RadarData>(it) }.getOrNull() }
            ?: RadarData()

    @Synchronized
    private fun save(change: (RadarData) -> RadarData) {
        val updated = change(_data.value)
        _data.value = updated
        prefs.edit().putString(KEY, json.encodeToString(updated)).apply()
    }

    private companion object {
        const val KEY = "data"
        const val KEY_RESCHEDULED = "rescheduled_v7"
        const val RADAR_MODEL = "claude-haiku-5-5"
        const val RADAR_PROMPT =
            "Eres un detector de pendientes. Revisa los correos de los últimos 3 días que pidan una acción " +
                "o respuesta y los eventos de los próximos 7 días. Responde SOLO un arreglo JSON, sin texto " +
                "adicional, de máximo 6 objetos: {\"title\": string, \"detail\": string, " +
                "\"source\": \"Gmail\"|\"Calendar\"|\"Drive\", \"due\": \"yyyy-MM-ddTHH:mm\" o null}. " +
                "Ignora publicidad. Si no hay nada, responde []."
    }
}
