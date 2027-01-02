package com.dremarc.zafiro.voice

import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.MediaStore
import com.dremarc.zafiro.data.youtube.LookupProblem
import com.dremarc.zafiro.data.youtube.LookupStep
import com.dremarc.zafiro.data.youtube.VideoLookup
import com.dremarc.zafiro.data.youtube.YouTubeParsing
import com.dremarc.zafiro.data.youtube.YouTubeResolver
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.reminders.ReminderMessages
import com.dremarc.zafiro.reminders.ReminderService
import com.dremarc.zafiro.system.AllowedAppsStore
import com.dremarc.zafiro.system.AppAccess
import com.dremarc.zafiro.system.SensitiveAppsPolicy
import com.dremarc.zafiro.system.SensitiveAppsStore
import com.dremarc.zafiro.system.SystemAppControl
import android.util.Log
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.dremarc.zafiro.data.voice.TranscriptStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URLEncoder

/**
 * Resultado de una orden. [message] es el texto completo (pantalla, historial, memoria de la IA, puente MCP).
 * [detail] es lo único que se dice en voz alta con los estilos cercano y breve cuando salió bien:
 * null -> se dice [message]; "" -> «Listo.»; "x" -> «Listo, x.». [spoken] sustituye a lo anterior
 * cuando varios pasos se juntan en uno (planes y macros).
 */
data class ActionResult(
    val ok: Boolean,
    val message: String,
    val detail: String? = null,
    val spoken: String? = null,
) {
    /** Frase corta para la voz; null si no hay versión corta y se dice [message]. */
    fun brief(): String? = spoken ?: detail?.let(SpokenDetail::listo)
}

/** Lo que recibe el puente MCP: siempre el texto completo, nunca la versión corta de la voz. */
fun ActionResult.bridgeText(): String = message

/** URLs de enlaces profundos, sin tocar Android para poder probarlas. */
object LinkBuilder {
    private fun enc(text: String): String = URLEncoder.encode(text, "UTF-8").replace("+", "%20")

    /** Solo dígitos, sin "+" ni prefijo 00; vacío si no hay número válido. */
    fun digits(number: String?): String {
        val d = number.orEmpty().filter { it.isDigit() }
        return if (d.startsWith("00")) d.drop(2) else d
    }

    fun whatsApp(number: String?, text: String): String {
        val d = digits(number)
        val query = if (text.isBlank()) "" else "?text=${enc(text)}"
        return if (d.isEmpty()) "https://wa.me/$query" else "https://wa.me/$d$query"
    }

    fun searchUrl(query: String): String = "https://www.google.com/search?q=${enc(query)}"
    fun youTubeResults(query: String): String = "https://www.youtube.com/results?search_query=${enc(query)}"
    fun mapsNavigation(destination: String): String = "google.navigation:q=${enc(destination)}"
    fun geo(destination: String): String = "geo:0,0?q=${enc(destination)}"
}

/** Ejecuta órdenes ya confirmadas con intents estándar de Android. */
class PhoneActions(
    private val context: Context,
    private val videos: YouTubeResolver = YouTubeResolver(),
    private val phone: () -> PhoneControl = { NoOpPhoneControl },
    private val reminders: ReminderService? = null,
    private val pendingAnswer: (suspend () -> String)? = null,
    /** Resultado de la comprobación posterior de la música; solo para el registro, nunca se dice en voz alta. */
    private val onPlaybackChecked: (Boolean) -> Unit = { Log.d("PhoneActions", "playback check: confirmed=$it") },
    /** Hora, fecha, batería, cuentas y WhatsApp por voz: se cumplen en el teléfono, sin IA. */
    private val offline: com.dremarc.zafiro.voice.offline.OfflineServices? = null,
) {

    /** Solo acepta salidas de [ConfirmationGate]; llamadas y mensajes exigen confirmación explícita. */
    suspend fun execute(outcome: GateOutcome.Execute): ActionResult {
        if (!outcome.isAllowed()) return ActionResult(false, tr("Cancelado."))
        return run(outcome.command)
    }

    suspend fun runMacro(
        macro: VoiceCommand.ModMacro,
        gate: ConfirmationGate,
        prepare: suspend (VoiceCommand) -> VoiceCommand = { it },
        confirm: suspend (VoiceCommand) -> Boolean,
    ): ActionResult = ModMacroRunner.run(
        macro.steps, gate, prepare, confirm, ::execute, keepReplies = macro.modId == AiActionParser.AI_PLAN,
    )

    private suspend fun run(command: VoiceCommand): ActionResult = when (command) {
        is VoiceCommand.OpenApp -> openApp(command.name)
        is VoiceCommand.OpenUrl -> openUrl(command)
        is VoiceCommand.Call -> call(command)
        is VoiceCommand.SendMessage -> send(command)
        is VoiceCommand.SetAlarm -> alarm(command)
        is VoiceCommand.SetTimer -> timer(command)
        is VoiceCommand.Navigate -> navigate(command.destination)
        is VoiceCommand.WebSearch -> webSearch(command.query)
        is VoiceCommand.PlayMusic -> playMusic(command)
        is VoiceCommand.PlayVideo -> playVideo(command)
        is VoiceCommand.MediaControl -> mediaControl(command)
        VoiceCommand.ListApps -> listApps()
        VoiceCommand.ReadNotifications -> readNotifications()
        is VoiceCommand.AddReminder -> addReminder(command)
        VoiceCommand.ListReminders -> listReminders()
        is VoiceCommand.Reply -> ActionResult(true, command.text)
        is VoiceCommand.Unknown -> ActionResult(false, tr("No he entendido la orden."))
        is VoiceCommand.ModMacro -> runMacro(command, ConfirmationGate(), confirm = { false })
        is VoiceCommand.AppControl -> appControl(command)
        is VoiceCommand.Stopwatch -> stopwatch(command.action)
        is VoiceCommand.LocalAsk -> localAsk(command)
        is VoiceCommand.WhatsAppVoice -> whatsAppVoice(command)
    }

    private fun stopwatch(action: com.dremarc.zafiro.voice.stopwatch.StopwatchCommand): ActionResult {
        val watch = com.dremarc.zafiro.voice.stopwatch.StopwatchController(context)
        val result = when (action) {
            com.dremarc.zafiro.voice.stopwatch.StopwatchCommand.START -> watch.start()
            com.dremarc.zafiro.voice.stopwatch.StopwatchCommand.PAUSE -> watch.pause()
            com.dremarc.zafiro.voice.stopwatch.StopwatchCommand.RESUME -> watch.resume()
            com.dremarc.zafiro.voice.stopwatch.StopwatchCommand.RESET -> watch.reset()
            com.dremarc.zafiro.voice.stopwatch.StopwatchCommand.STOP -> watch.stop()
            com.dremarc.zafiro.voice.stopwatch.StopwatchCommand.STATUS -> watch.status()
        }
        return ActionResult(true, result.message)
    }

    private suspend fun localAsk(command: VoiceCommand.LocalAsk): ActionResult {
        val text = offline?.localAnswer?.invoke(command.question).orEmpty()
        return if (text.isBlank()) ActionResult(false, tr("No pude responder eso en el teléfono.")) else ActionResult(true, text)
    }

    private suspend fun whatsAppVoice(command: VoiceCommand.WhatsAppVoice): ActionResult {
        val answer = offline?.whatsApp?.invoke(command.command)
        return if (answer == null || answer.spoken.isBlank()) {
            ActionResult(false, tr("No pude leer WhatsApp ahora."))
        } else {
            ActionResult(true, answer.spoken)
        }
    }

    private fun launch(intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }

    private fun view(uri: String, pkg: String? = null): Boolean =
        launch(Intent(Intent.ACTION_VIEW, Uri.parse(uri)).apply { if (pkg != null) setPackage(pkg) })

    /**
     * Apps con icono en el lanzador. Guardada unos minutos y calculada SIEMPRE fuera del hilo principal:
     * preguntar al PackageManager y leer la etiqueta de cada app tardaba segundos con el hilo principal bloqueado
     * (la pantalla no respondía tras «abre Claude»). Se renueva al instalar o quitar una app.
     */
    internal suspend fun launcherApps(): List<Pair<String, String>> {
        watchPackages(context)
        return appsCache.get(Dispatchers.Default) { loadLauncherApps() }
    }

    private fun loadLauncherApps(): List<Pair<String, String>> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
            .distinctBy { it.second }
            .sortedBy { it.first.lowercase() }
    }

    /** Calienta la lista de apps para que la primera orden no espere; se ignora si falla. */
    fun prefetchApps(scope: CoroutineScope) {
        scope.launch(Dispatchers.Default) { runCatching { launcherApps() } }
    }

    internal fun findApp(name: String, apps: List<Pair<String, String>>): Pair<String, String>? = bestApp(name, apps)

    private suspend fun openApp(name: String): ActionResult {
        val app = when (val match = AppMatcher.resolve(name, launcherApps())) {
            is AppMatch.Found -> match.app
            is AppMatch.Ambiguous ->
                return ActionResult(false, tr("¿Cuál abro: {0}? Dímelo otra vez con el nombre completo.", match.options.joinToString(" o ") { it.first }))
            AppMatch.None -> return ActionResult(false, notInstalled(name))
        }
        val intent = context.packageManager.getLaunchIntentForPackage(app.second)
            ?: return ActionResult(false, tr("No puedo abrir {0}.", app.first))
        if (launch(intent)) {
            // Abrir una app sensible sí se puede; solo se avisa de que Zafiro no mirará la pantalla.
            val note = if (SensitiveAppsStore.get(context).isSensitive(app.second)) " " + tr("Mientras esté abierta, Zafiro no mira la pantalla.") else ""
            return ActionResult(true, tr("Abriendo {0}.", app.first) + note, detail = "")
        }
        return ActionResult(false, tr("No puedo abrir {0}.", app.first))
    }

    /** App conocida («Claude») que no está instalada: se dice con su nombre; si no, el nombre que se oyó. */
    private fun notInstalled(heard: String): String {
        val known = AppAliases.likely(heard)
        return if (known != null) tr("No tienes {0} instalada.", known) else tr("No encuentro ninguna app llamada {0}.", heard)
    }

    /** Solo apps de la lista permitida; abre la app y deja que cada paso pida su sí en pantalla. */
    private suspend fun appControl(command: VoiceCommand.AppControl): ActionResult {
        val app = findApp(command.app, launcherApps())
            ?: return ActionResult(false, notInstalled(command.app))
        when (AllowedAppsStore.get(context).access(app.second)) {
            AppAccess.ALLOWED -> Unit
            AppAccess.BLOCKED -> return ActionResult(false, tr("Por seguridad no controlo {0}.", app.first))
            AppAccess.SENSITIVE -> return ActionResult(false, SensitiveAppsPolicy.refusal(app.first))
            AppAccess.NOT_IN_LIST, AppAccess.NO_APP -> return ActionResult(
                false,
                tr("{0} no está en tu lista de apps permitidas. Añádela en Ajustes → Control de apps.", app.first),
            )
        }
        if (!phone().isAvailable) return ActionResult(false, tr("Activa la accesibilidad de Zafiro para controlar apps."))
        val intent = context.packageManager.getLaunchIntentForPackage(app.second)
            ?: return ActionResult(false, tr("No puedo abrir {0}.", app.first))
        if (!launch(intent)) return ActionResult(false, tr("No puedo abrir {0}.", app.first))
        return SystemAppControl.run(context, app.first, app.second, command.steps)
    }

    private fun browsers(): List<BrowserApp> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).addCategory(Intent.CATEGORY_BROWSABLE)
        return runCatching { pm.queryIntentActivities(intent, PackageManager.MATCH_ALL) }.getOrDefault(emptyList())
            .map { BrowserApp(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
            .distinctBy { it.packageName }
    }

    private fun openUrl(command: VoiceCommand.OpenUrl): ActionResult {
        val known = command.url?.let { WebLinks.validate(it) } ?: WebLinks.resolve(command.site)
        val url = known ?: WebLinks.validate(LinkBuilder.searchUrl(command.site))
            ?: return ActionResult(false, tr("No puedo abrir {0}.", command.site))
        val name = WebLinks.displayName(url)
        val wanted = command.browser?.takeIf { it.isNotBlank() }
        val browser = wanted?.let { BrowserMatch.pick(it, browsers()) }
        val inBrowser = browser != null && view(url, browser.packageName)
        if (!inBrowser && !view(url)) return ActionResult(false, tr("No hay navegador disponible."))
        return when {
            known == null -> ActionResult(true, tr("No conozco la web {0}; la busco en internet.", command.site), detail = "")
            inBrowser -> ActionResult(true, tr("Abriendo {0} en {1}.", name, browser!!.label), detail = "")
            wanted != null -> ActionResult(true, tr("{0} no está instalado. Abro {1} en el navegador predeterminado.", wanted, name), detail = "")
            else -> ActionResult(true, tr("Abriendo {0}.", name), detail = "")
        }
    }

    private fun call(command: VoiceCommand.Call): ActionResult {
        val number = command.number ?: command.target.takeIf { it.any(Char::isDigit) && it.all { c -> c.isDigit() || c in "+ -()" } }
        val who = command.displayName ?: command.target
        if (number == null) return ActionResult(false, tr("No encuentro el número de {0}. Dame permiso de contactos o dime el número.", who))
        val ok = launch(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number))))
        return if (ok) ActionResult(true, tr("Marcando a {0}. Pulsa llamar para terminar.", who), detail = SpokenDetail.call())
        else ActionResult(false, tr("No puedo abrir el marcador."))
    }

    private suspend fun send(command: VoiceCommand.SendMessage): ActionResult {
        val who = command.displayName ?: command.contact
        return when (command.channel) {
            MessageChannel.SMS -> {
                if (command.number == null) return ActionResult(false, tr("No encuentro el número de {0}. Dame permiso de contactos.", who))
                val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(command.number)))
                    .putExtra("sms_body", command.text)
                if (launch(intent)) ActionResult(true, tr("Mensaje para {0} preparado. Pulsa enviar en la app de SMS.", who), detail = SpokenDetail.sms())
                else ActionResult(false, tr("No hay app de SMS disponible."))
            }
            MessageChannel.WHATSAPP -> {
                val control = phone()
                if (command.number == null) {
                    // Sin número no hay enlace directo: con accesibilidad se busca el chat y se deja escrito,
                    // sin pulsar Enviar, porque el nombre podría casar con otro chat distinto del confirmado.
                    if (control.isAvailable) {
                        // Escribir en el chat es actuar dentro de WhatsApp: si el usuario lo marcó sensible, no.
                        val sensitive = SensitiveAppsStore.get(context)
                        if (WHATSAPP_PACKAGES.any(sensitive::isSensitive)) return ActionResult(false, SensitiveAppsPolicy.refusal("WhatsApp"))
                        val prepared = control.sendMessageViaApp(WHATSAPP_PACKAGES.first(), command.contact, command.text, confirmedSend = false)
                        return if (prepared) ActionResult(true, tr("Mensaje para {0} preparado en WhatsApp. Pulsa enviar.", who), detail = SpokenDetail.whatsApp(withNumber = false))
                        else ActionResult(false, tr("No pude preparar el mensaje para {0} en WhatsApp.", who))
                    }
                    return ActionResult(false, tr("No encuentro el número de {0}. Dame permiso de contactos.", who))
                }
                val url = LinkBuilder.whatsApp(command.number, command.text)
                val opened = WHATSAPP_PACKAGES.any { view(url, it) } || view(url)
                if (!opened) return ActionResult(false, tr("No puedo abrir WhatsApp."))
                // Zafiro nunca pulsa Enviar en WhatsApp: deja el chat abierto con el texto escrito
                // y el usuario lo envía él mismo (pedido del dueño). Ver WhatsAppSendPolicy.
                ActionResult(true, tr("Mensaje para {0} preparado en WhatsApp. Pulsa enviar.", who), detail = SpokenDetail.whatsApp(withNumber = true))
            }
        }
    }

    private fun alarm(command: VoiceCommand.SetAlarm): ActionResult {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, command.hour)
            .putExtra(AlarmClock.EXTRA_MINUTES, command.minute)
            .putExtra(AlarmClock.EXTRA_MESSAGE, command.label.ifBlank { "Zafiro" })
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        val time = "%02d:%02d".format(command.hour, command.minute)
        return if (launch(intent)) ActionResult(true, tr("Alarma puesta a las {0}.", time), detail = SpokenDetail.alarm(command.hour, command.minute))
        else ActionResult(false, tr("No hay app de reloj disponible."))
    }

    private fun timer(command: VoiceCommand.SetTimer): ActionResult {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, command.seconds)
            .putExtra(AlarmClock.EXTRA_MESSAGE, command.label.ifBlank { "Zafiro" })
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        return if (launch(intent)) ActionResult(true, tr("Temporizador de {0} puesto.", describeSeconds(command.seconds)), detail = SpokenDetail.timer(command.seconds))
        else ActionResult(false, tr("No hay app de reloj disponible."))
    }

    private fun navigate(destination: String): ActionResult {
        val ok = view(LinkBuilder.mapsNavigation(destination)) || view(LinkBuilder.geo(destination))
        return if (ok) ActionResult(true, tr("Navegando a {0}.", destination), detail = SpokenDetail.navigate(destination))
        else ActionResult(false, tr("No hay app de mapas disponible."))
    }

    private fun webSearch(query: String): ActionResult {
        val intent = Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, query)
        val ok = launch(intent) || view(LinkBuilder.searchUrl(query))
        return if (ok) ActionResult(true, tr("Buscando {0}.", query), detail = "")
        else ActionResult(false, tr("No hay navegador disponible."))
    }

    private suspend fun mediaControl(command: VoiceCommand.MediaControl): ActionResult =
        MediaControl(context).perform(command.action)

    private suspend fun playMusic(command: VoiceCommand.PlayMusic): ActionResult {
        val apps = launcherApps()
        val explicit = command.app.takeIf { it.isNotBlank() }?.let { findApp(it, apps) }
        val request = MusicQuery.split(command.query, knownArtists())
        // Sin app pedida se evita el selector del sistema («¿con qué app?»): la predeterminada, la última elegida
        // o la primera que entienda la orden. Todo fuera del hilo principal.
        val target = explicit?.second ?: if (command.app.isBlank()) chooseMusicApp() else null
        if (explicit != null) rememberMusicApp(explicit.second)
        if (PlaybackPolicy.route(command.query, command.app, target) == PlaybackRoute.YOUTUBE_VIDEO) {
            return playOnYouTube(command.query)
        }
        val intent = searchIntent(request, target)
        val wasActive = audioActive()
        if (launch(intent)) {
            val appName = apps.firstOrNull { it.second == target }?.first
            if (target == YOUTUBE_PACKAGE) return ActionResult(true, tr("Abriendo {0}.", appName ?: "YouTube"), detail = "")
            // Se responde ya: comprobar si suena tarda segundos y nunca cambia lo que se dice.
            // Si la app solo se abrió y no suena nada, una única pulsación de «play» (ver checkPlaybackLater).
            checkPlaybackLater(wasActive, nudge = true)
            return PlaybackPolicy.searchIntentResult(command.query, appName)
        }
        // La app no entiende «reproducir desde búsqueda»: su enlace de búsqueda, y si no, solo abrirla.
        val app = explicit ?: target?.let { pkg -> apps.firstOrNull { it.second == pkg } }
            ?: findApp("spotify", apps) ?: findApp("youtube music", apps)
        MusicDeepLinks.search(app?.second, command.query)?.let { link ->
            if (app != null && view(link, app.second)) {
                return ActionResult(true, tr("Abrí la búsqueda de {0} en {1}, pero no puedo confirmar que esté sonando.", command.query.ifBlank { tr("música") }, app.first), detail = "")
            }
        }
        val launchIntent = app?.let { context.packageManager.getLaunchIntentForPackage(it.second) }
        if (launchIntent != null && launch(launchIntent)) {
            return ActionResult(false, tr("He abierto {0}, pero no pude iniciar la búsqueda de {1}.", app.first, command.query.ifBlank { tr("música") }))
        }
        return ActionResult(false, tr("No encuentro una app de música."))
    }

    private fun knownArtists(): List<String> =
        runCatching { TranscriptStore.get(context).artists.value }.getOrDefault(emptyList())

    private fun searchIntent(request: MusicRequest, target: String?): Intent =
        Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
            request.extras().forEach { (key, value) -> putExtra(key, value) }
            target?.let { setPackage(it) }
        }

    /** Paquete que atiende «reproducir desde búsqueda» sin preguntar; null si ninguno (se usa el intent abierto). */
    private suspend fun chooseMusicApp(): String? = withContext(Dispatchers.Default) {
        val probe = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
            .putExtra(MediaStore.EXTRA_MEDIA_FOCUS, MusicRequest.FOCUS_ANY)
            .putExtra(SearchManager.QUERY, "x")
        val pm = context.packageManager
        val handlers = runCatching { pm.queryIntentActivities(probe, PackageManager.MATCH_DEFAULT_ONLY) }
            .getOrDefault(emptyList()).map { it.activityInfo.packageName }.distinct()
        // El selector de Android se llama «android»: no es una app elegida.
        val systemDefault = defaultHandler(probe)?.takeIf { it != "android" && !it.startsWith("com.android.internal") }
        val remembered = context.getSharedPreferences(MUSIC_PREFS, Context.MODE_PRIVATE).getString(MUSIC_KEY, null)
        MusicAppChoice.pick(handlers, systemDefault, remembered)?.also { if (it == systemDefault) rememberMusicApp(it) }
    }

    private fun rememberMusicApp(pkg: String) {
        context.getSharedPreferences(MUSIC_PREFS, Context.MODE_PRIVATE).edit().putString(MUSIC_KEY, pkg).apply()
    }

    private suspend fun playOnYouTube(query: String): ActionResult {
        val video = (withContext(Dispatchers.IO) { videos.search(query) } as? VideoLookup.Found)?.video
        if (video != null && YouTubeParsing.isVideoId(video.id)) {
            val wasActive = audioActive()
            if (openVideo(video.id)) {
                checkPlaybackLater(wasActive)
                return PlaybackPolicy.videoResult(video.title, video.channel)
            }
        }
        val url = LinkBuilder.youTubeResults(query)
        return if (view(url, YOUTUBE_PACKAGE) || view(url)) PlaybackPolicy.resultsResult(query)
        else ActionResult(false, tr("No hay navegador disponible."))
    }

    /**
     * Comprueba después, sin bloquear la respuesta, si empezó a sonar algo. Nunca cambia lo dicho.
     * Con [nudge]: si la app se abrió pero no suena nada, manda UNA tecla «play» (nunca se repite) y vuelve a mirar.
     */
    private fun checkPlaybackLater(wasActive: Boolean, nudge: Boolean = false) {
        checkScope.launch {
            var confirmed = runCatching {
                if (nudge) PlaybackPolicy.confirm(wasActive, ::audioActive, maxSamples = NUDGE_SAMPLES)
                else PlaybackPolicy.confirm(wasActive, ::audioActive)
            }.getOrDefault(false)
            if (nudge && PlaybackPolicy.shouldNudge(wasActive, confirmed, alreadyNudged = false)) {
                runCatching { pressPlayOnce() }
                confirmed = runCatching { PlaybackPolicy.confirm(false, ::audioActive) }.getOrDefault(false)
            }
            runCatching { onPlaybackChecked(confirmed) }
        }
    }

    /** Una pulsación de «play» (bajada y subida) hacia la app de música que acaba de abrirse. */
    private fun pressPlayOnce() {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val down = SystemClock.uptimeMillis()
        audio.dispatchMediaKeyEvent(KeyEvent(down, down, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY, 0))
        audio.dispatchMediaKeyEvent(KeyEvent(down, SystemClock.uptimeMillis(), KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY, 0))
    }

    private fun defaultHandler(intent: Intent): String? =
        context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName

    private fun audioActive(): Boolean =
        (context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager)?.isMusicActive ?: true

    private fun openVideo(id: String): Boolean {
        val app = Intent(Intent.ACTION_VIEW, Uri.parse("vnd.youtube:$id")).setPackage(YOUTUBE_PACKAGE)
        val url = "https://www.youtube.com/watch?v=$id"
        return launch(app) || view(url, YOUTUBE_PACKAGE) || view(url)
    }

    private suspend fun playVideo(command: VoiceCommand.PlayVideo): ActionResult {
        val what = listOf(command.channel, command.query).filter { it.isNotBlank() }.joinToString(" ")
        val lookup = withContext(Dispatchers.IO) {
            if (command.latest) videos.latest(command.channel) else videos.search(what)
        }
        val video = when (lookup) {
            is VideoLookup.Failed -> return ActionResult(false, videoFailure(lookup.step, lookup.problem))
            is VideoLookup.Found -> lookup.video
        }
        if (!YouTubeParsing.isVideoId(video.id)) return ActionResult(false, videoFailure(LookupStep.SEARCH, LookupProblem.NOT_FOUND))
        if (!openVideo(video.id)) return ActionResult(false, tr("Encontré el video, pero no puedo abrir YouTube ni un navegador."))
        return PlaybackPolicy.videoResult(video.title, video.channel)
    }

    private fun videoFailure(step: LookupStep, problem: LookupProblem): String {
        val stepText = when (step) {
            LookupStep.CHANNEL -> tr("buscar el canal")
            LookupStep.FEED -> tr("leer los videos del canal")
            LookupStep.SEARCH -> tr("buscar el video")
        }
        val problemText = when (problem) {
            LookupProblem.NETWORK -> tr("sin conexión con YouTube")
            LookupProblem.BLOCKED -> tr("YouTube bloqueó la consulta")
            LookupProblem.NOT_FOUND -> tr("sin resultados")
        }
        return tr("No pude abrir el video. Falló el paso «{0}»: {1}.", stepText, problemText)
    }

    private suspend fun addReminder(command: VoiceCommand.AddReminder): ActionResult {
        val service = reminders ?: return ActionResult(false, tr("Los recordatorios no están disponibles."))
        val added = withContext(Dispatchers.IO) { service.addFromText(command.text) }
        val (ok, message) = ReminderMessages.of(added)
        return ActionResult(ok, message, detail = ReminderMessages.detail(added))
    }

    private suspend fun listReminders(): ActionResult {
        pendingAnswer?.let { return ActionResult(true, it()) }
        val service = reminders ?: return ActionResult(false, tr("Los recordatorios no están disponibles."))
        return ActionResult(true, withContext(Dispatchers.IO) { service.summaryText() })
    }

    private suspend fun listApps(): ActionResult {
        val names = launcherApps().map { it.first }
        if (names.isEmpty()) return ActionResult(false, tr("No puedo ver las apps instaladas."))
        val shown = names.take(MAX_LISTED_APPS).joinToString(", ")
        val extra = if (names.size > MAX_LISTED_APPS) " " + tr("y {0} más.", names.size - MAX_LISTED_APPS) else ""
        return ActionResult(true, tr("Tienes {0} apps: {1}.", names.size, shown) + extra)
    }

    private fun readNotifications(): ActionResult {
        val control = phone()
        if (!control.canReadNotifications) {
            return ActionResult(false, tr("Para leer notificaciones activa el acceso de Zafiro en Ajustes del sistema."))
        }
        val items = control.readNotifications().take(MAX_NOTIFICATIONS)
        if (items.isEmpty()) return ActionResult(true, tr("No tienes notificaciones."))
        return ActionResult(true, items.joinToString(". ") { "${it.app}: ${it.title} ${it.text}".trim() })
    }

    private fun describeSeconds(seconds: Int): String {
        val h = seconds / 3600
        val m = seconds % 3600 / 60
        val s = seconds % 60
        return listOfNotNull(
            h.takeIf { it > 0 }?.let { tr("{0} h", it) },
            m.takeIf { it > 0 }?.let { tr("{0} min", it) },
            s.takeIf { it > 0 }?.let { tr("{0} s", it) },
        ).joinToString(" ")
    }

    private companion object {
        val WHATSAPP_PACKAGES = listOf("com.whatsapp", "com.whatsapp.w4b")
        const val YOUTUBE_PACKAGE = PlaybackPolicy.YOUTUBE_PACKAGE
        const val MAX_LISTED_APPS = 25
        const val MAX_NOTIFICATIONS = 8
        val checkScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        const val NUDGE_SAMPLES = 5
        const val MUSIC_PREFS = "zafiro_music_app"
        const val MUSIC_KEY = "package"
        const val APPS_TTL_MS = 10 * 60 * 1000L

        /** Una sola lista para toda la app (el controlador y el puente crean cada uno su PhoneActions). */
        val appsCache = AppListCache<Pair<String, String>>(APPS_TTL_MS) { System.currentTimeMillis() }

        @Volatile private var watching = false

        /** Instalar, quitar o actualizar una app invalida la lista guardada. */
        @Synchronized
        fun watchPackages(context: Context) {
            if (watching) return
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addAction(Intent.ACTION_PACKAGE_REPLACED)
                addDataScheme("package")
            }
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) = appsCache.invalidate()
            }
            watching = runCatching {
                ContextCompat.registerReceiver(context.applicationContext, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            }.isSuccess
        }
    }
}

/** Elige la app instalada cuyo nombre mejor casa con lo dicho; si dos se parecen igual, no elige ninguna. */
internal fun bestApp(name: String, apps: List<Pair<String, String>>): Pair<String, String>? =
    (AppMatcher.resolve(name, apps) as? AppMatch.Found)?.app
