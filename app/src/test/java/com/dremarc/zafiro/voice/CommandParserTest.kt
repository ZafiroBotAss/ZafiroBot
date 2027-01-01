package com.dremarc.zafiro.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandParserTest {

    private fun parse(text: String) = CommandParser.parse(text)

    @Test fun es_openApp() = assertEquals(VoiceCommand.OpenApp("Spotify"), parse("Zafiro, abre Spotify"))
    @Test fun es_openAppConPuedes() = assertEquals(VoiceCommand.OpenApp("YouTube"), parse("puedes abrir YouTube"))
    @Test fun es_openAppConMePuedes() = assertEquals(VoiceCommand.OpenApp("YouTube"), parse("¿Me puedes abrir YouTube, por favor?"))
    @Test fun es_openAppConQuieroQue() = assertEquals(VoiceCommand.OpenApp("YouTube"), parse("quiero que abras YouTube"))
    @Test fun es_openAppZafiroPodrias() = assertEquals(VoiceCommand.OpenApp("YouTube"), parse("Zafiro, podrías abrir YouTube"))
    @Test fun en_openAppCanYou() = assertEquals(VoiceCommand.OpenApp("YouTube"), parse("can you open YouTube"))
    @Test fun pt_openAppVocePode() = assertEquals(VoiceCommand.OpenApp("YouTube"), parse("você pode abrir o YouTube"))
    @Test fun es_openAppWithArticle() = assertEquals(VoiceCommand.OpenApp("cámara"), parse("abre la app de cámara"))
    @Test fun en_openApp() = assertEquals(VoiceCommand.OpenApp("Telegram"), parse("open Telegram"))
    @Test fun fr_openApp() = assertEquals(VoiceCommand.OpenApp("Gmail"), parse("ouvre Gmail"))
    @Test fun pt_openApp() = assertEquals(VoiceCommand.OpenApp("Instagram"), parse("abra o Instagram"))

    @Test fun es_whatsappWithBody() =
        assertEquals(
            VoiceCommand.SendMessage(MessageChannel.WHATSAPP, "Ana", "llego tarde"),
            parse("Zafiro, mándale un mensaje a Ana que llego tarde"),
        )

    @Test fun es_whatsappExplicit() =
        assertEquals(
            VoiceCommand.SendMessage(MessageChannel.WHATSAPP, "Pedro", "nos vemos mañana"),
            parse("envía un whatsapp a Pedro diciendo nos vemos mañana"),
        )

    @Test fun es_dile() =
        assertEquals(
            VoiceCommand.SendMessage(MessageChannel.WHATSAPP, "mamá", "ya voy"),
            parse("dile a mamá que ya voy"),
        )

    @Test fun es_smsWithBody() =
        assertEquals(
            VoiceCommand.SendMessage(MessageChannel.SMS, "Luis", "te llamo luego"),
            parse("manda un sms a Luis que te llamo luego"),
        )

    @Test fun es_messageWithoutBody() =
        assertEquals(
            VoiceCommand.SendMessage(MessageChannel.WHATSAPP, "Ana", ""),
            parse("mándale un mensaje a Ana"),
        )

    @Test fun en_sendMessage() =
        assertEquals(
            VoiceCommand.SendMessage(MessageChannel.WHATSAPP, "John", "I am on my way"),
            parse("send a message to John saying I am on my way"),
        )

    @Test fun en_textIsSms() =
        assertEquals(
            VoiceCommand.SendMessage(MessageChannel.SMS, "Kate", "running late"),
            parse("text Kate saying running late"),
        )

    @Test fun pt_sendMessage() =
        assertEquals(
            VoiceCommand.SendMessage(MessageChannel.WHATSAPP, "Maria", "chego já"),
            parse("manda uma mensagem para Maria dizendo chego já"),
        )

    @Test fun fr_sendMessage() =
        assertEquals(
            VoiceCommand.SendMessage(MessageChannel.WHATSAPP, "Paul", "j'arrive"),
            parse("envoie un message à Paul disant j'arrive"),
        )

    @Test fun es_call() = assertEquals(VoiceCommand.Call("Ana"), parse("llama a Ana"))
    @Test fun es_callPlease() = assertEquals(VoiceCommand.Call("mi mamá"), parse("Zafiro, llama a mi mamá por favor"))
    @Test fun en_call() = assertEquals(VoiceCommand.Call("John"), parse("call John"))
    @Test fun pt_call() = assertEquals(VoiceCommand.Call("Carlos"), parse("ligar para Carlos"))
    @Test fun fr_call() = assertEquals(VoiceCommand.Call("Julie"), parse("appelle Julie"))
    @Test fun callNumber() = assertEquals(VoiceCommand.Call("612 345 678"), parse("llama al 612 345 678"))

    @Test fun es_alarm() = assertEquals(VoiceCommand.SetAlarm(7, 30), parse("pon una alarma a las 7:30"))
    @Test fun es_alarmAfternoon() = assertEquals(VoiceCommand.SetAlarm(19, 0), parse("despiértame a las 7 de la tarde"))
    @Test fun es_alarmHalf() = assertEquals(VoiceCommand.SetAlarm(8, 30), parse("alarma para las 8 y media"))
    @Test fun en_alarm() = assertEquals(VoiceCommand.SetAlarm(6, 45), parse("set an alarm for 6:45 am"))
    @Test fun en_alarmPm() = assertEquals(VoiceCommand.SetAlarm(21, 0), parse("set an alarm for 9 pm"))
    @Test fun fr_alarm() = assertEquals(VoiceCommand.SetAlarm(7, 30), parse("mets une alarme à 7h30"))

    @Test fun es_timer() = assertEquals(VoiceCommand.SetTimer(300), parse("pon un temporizador de 5 minutos"))
    @Test fun en_timer() = assertEquals(VoiceCommand.SetTimer(5400), parse("set a timer for 1 hour 30 minutes"))
    @Test fun es_relativeAlarmIsTimer() = assertEquals(VoiceCommand.SetTimer(600), parse("pon una alarma en 10 minutos"))
    @Test fun fr_timer() = assertEquals(VoiceCommand.SetTimer(120), parse("minuteur de 2 minutes"))

    @Test fun es_navigate() = assertEquals(VoiceCommand.Navigate("la estación de tren"), parse("llévame a la estación de tren"))
    @Test fun en_navigate() = assertEquals(VoiceCommand.Navigate("the airport"), parse("navigate to the airport"))
    @Test fun en_takeMe() = assertEquals(VoiceCommand.Navigate("Central Park"), parse("take me to Central Park"))

    @Test fun es_search() = assertEquals(VoiceCommand.WebSearch("recetas de pizza"), parse("busca en google recetas de pizza"))
    @Test fun en_search() = assertEquals(VoiceCommand.WebSearch("weather in Madrid"), parse("search for weather in Madrid"))

    @Test fun es_listApps() = assertEquals(VoiceCommand.ListApps, parse("¿Qué apps tengo?"))
    @Test fun en_listApps() = assertEquals(VoiceCommand.ListApps, parse("list my installed apps"))
    @Test fun es_notifications() = assertEquals(VoiceCommand.ReadNotifications, parse("léeme las notificaciones"))
    @Test fun en_notifications() = assertEquals(VoiceCommand.ReadNotifications, parse("read my notifications"))

    @Test fun es_playMusic() = assertEquals(VoiceCommand.PlayMusic("Shakira"), parse("pon música de Shakira"))
    @Test fun es_playMusicApp() = assertEquals(VoiceCommand.PlayMusic("Bad Bunny", "Spotify"), parse("reproduce Bad Bunny en Spotify"))
    @Test fun en_playMusic() = assertEquals(VoiceCommand.PlayMusic("Queen"), parse("play Queen"))
    @Test fun bareMusic() = assertEquals(VoiceCommand.PlayMusic(""), parse("pon música"))

    @Test fun wakeWordVariants() {
        assertEquals(VoiceCommand.OpenApp("Maps"), parse("Oye Zafiro abre Maps"))
        assertEquals(VoiceCommand.OpenApp("Maps"), parse("hey Zafiro, open Maps"))
    }

    @Test fun unknownReturnsNull() {
        assertNull(parse("cuéntame un chiste"))
        assertNull(parse("what is the capital of France"))
        assertNull(parse(""))
        assertNull(parse("Zafiro"))
    }

    @Test fun affirmations() {
        assertEquals(true, CommandParser.affirmation("sí"))
        assertEquals(true, CommandParser.affirmation("sí, mándalo"))
        assertEquals(true, CommandParser.affirmation("yes"))
        assertEquals(false, CommandParser.affirmation("no"))
        assertEquals(false, CommandParser.affirmation("no, cancela"))
        assertEquals(false, CommandParser.affirmation("cancel"))
        assertNull(CommandParser.affirmation("quizá luego"))
        assertNull(CommandParser.affirmation("llama a Pedro y dile que sí"))
    }

    @Test fun foldKeepsLength() {
        val text = "Mándale ÁÉÍÓÚ ñ"
        assertEquals(text.length, fold(text).length)
        assertTrue(fold(text).startsWith("mandale"))
        assertFalse(fold(text).contains('á'))
    }

    @Test fun es_latestVideo() = assertEquals(VoiceCommand.PlayVideo("MrBeast"), parse("abre el último video de MrBeast"))
    @Test fun es_latestVideoMasReciente() = assertEquals(VoiceCommand.PlayVideo("MrBeast"), parse("ponme el video más reciente de MrBeast"))
    @Test fun en_latestVideo() = assertEquals(VoiceCommand.PlayVideo("Veritasium"), parse("play the latest video from Veritasium"))
    @Test fun es_videoWithTopicGoesToAi() = assertNull(parse("abre el video de MrBeast sobre la isla"))
    @Test fun es_openYoutubeStaysApp() = assertEquals(VoiceCommand.OpenApp("YouTube"), parse("abre YouTube"))

    @Test fun es_politePongasCancion() = assertEquals(VoiceCommand.PlayMusic("Milo J"), parse("quiero que pongas una canción de Milo J"))
    @Test fun es_accentedPongame() = assertEquals(VoiceCommand.PlayMusic("Milo J"), parse("póngame una canción de Milo J"))
    @Test fun es_oirCancion() = assertEquals(VoiceCommand.PlayMusic("Milo J"), parse("oír una canción de Milo J"))
    @Test fun es_bareSong() = assertEquals(VoiceCommand.PlayMusic("Milo J"), parse("una canción de Milo J"))
    @Test fun es_openSong() = assertEquals(VoiceCommand.PlayMusic("Milo J"), parse("abre una canción de Milo J"))
    @Test fun es_latestSongSearch() = assertEquals(VoiceCommand.PlayMusic("Milo J"), parse("busca la última canción de Milo J"))
    @Test fun es_searchSongWithoutNameAsks() = assertEquals(VoiceCommand.Reply("¿Cuál?"), parse("busca una canción"))
    @Test fun es_playVideoOf() = assertEquals(VoiceCommand.PlayVideo("", "Milo J", false), parse("pon un video de Milo J"))
    @Test fun es_openSpotifyAndPlay() = assertEquals(VoiceCommand.PlayMusic("Milo J", "spotify"), parse("abre Spotify y pon una canción de Milo J"))
    @Test fun es_openSpotifyAndSearch() = assertEquals(VoiceCommand.PlayMusic("Milo J", "spotify"), parse("abre Spotify y busca Milo J"))
    @Test fun es_ponteIsNotMusic() = assertNull(parse("ponte a estudiar"))
    @Test fun es_verWithoutMusicNounIsNotMusic() = assertNull(parse("quiero ver cómo está el clima"))
    @Test fun es_verVideoStaysAi() = assertNull(parse("ver un video de cocina"))
    @Test fun es_videoWithTopicAfterPonStaysAi() = assertNull(parse("pon el video de MrBeast sobre la isla"))
    private fun media(a: MediaAction) = VoiceCommand.MediaControl(a)
    @Test fun es_unToqueSubeBaja() {
        assertEquals(media(MediaAction.VOLUME_UP), parse("sube un toque"))
        assertEquals(media(MediaAction.VOLUME_DOWN), parse("baja un toque el volumen"))
    }
    @Test fun es_rolaEsCancion() {
        assertEquals(VoiceCommand.PlayMusic("Queen"), parse("pon una rola de Queen"))
        assertEquals(media(MediaAction.NEXT), parse("pon otra rola"))
    }
    @Test fun es_muyFuerteMuyBajo() {
        assertEquals(media(MediaAction.VOLUME_DOWN), parse("está muy fuerte"))
        assertEquals(media(MediaAction.VOLUME_UP), parse("no se escucha"))
    }
    @Test fun es_ponlaDeNuevoLaDeAntes() {
        assertEquals(media(MediaAction.RESTART), parse("ponla de nuevo"))
        assertEquals(media(MediaAction.PREVIOUS), parse("pon la de antes"))
        assertEquals(media(MediaAction.NEXT), parse("pon otra"))
    }
    @Test fun es_colloquialMediaInsideSentencesIsNotControl() {
        listOf(
            "dile a ana que esta muy fuerte la música",
            "no se escucha bien el mensaje",
            "dile a ana que no se oye",
            "pon otra vez el mensaje de ana",
        ).forEach { assertFalse(it, parse(it) is VoiceCommand.MediaControl) }
    }
}
