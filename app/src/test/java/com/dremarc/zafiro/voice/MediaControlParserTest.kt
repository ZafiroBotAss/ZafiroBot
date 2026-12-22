package com.dremarc.zafiro.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaControlParserTest {

    private fun assertControl(action: MediaAction, vararg phrases: String) {
        for (phrase in phrases) {
            assertEquals(phrase, VoiceCommand.MediaControl(action), CommandParser.parse(phrase))
        }
    }

    @Test fun pause() = assertControl(
        MediaAction.PAUSE,
        "pausa", "pausa la música", "pausa la canción", "pon en pausa", "pausa el video", "Zafiro, pausa la música",
        "oye pausa", "puedes pausar la música por favor", "pause", "pause the music", "put it on pause",
        "pausa a música", "pausar a música", "pause la musique", "mets en pause",
    )

    @Test fun stop() = assertControl(
        MediaAction.STOP,
        "detén", "detén la canción", "párala", "para la música", "para la canción", "detente", "para de sonar",
        "stop", "stop the music", "stop music", "para a música", "para de tocar", "arrête", "arrête la musique",
    )

    @Test fun resume() = assertControl(
        MediaAction.RESUME,
        "continúa", "continua", "continúa la canción", "dale a continuar a la canción", "dale continuar",
        "reanuda", "reanudar", "sigue", "sigue la música", "dale play", "dale play a la canción", "quita la pausa",
        "resume", "resume music", "continue", "unpause", "continua a música", "reprends", "reprends la musique",
    )

    @Test fun next() = assertControl(
        MediaAction.NEXT,
        "siguiente", "siguiente canción", "la siguiente", "pasa a la siguiente", "salta", "saltar canción",
        "cambia de canción", "otra canción", "pon la siguiente", "next", "next song", "skip", "skip this song",
        "próxima", "próxima música", "passa para a próxima", "suivante", "passe à la suivante", "chanson suivante",
    )

    @Test fun previous() = assertControl(
        MediaAction.PREVIOUS,
        "anterior", "canción anterior", "la anterior", "regresa", "vuelve a la anterior", "pon la anterior",
        "previous", "previous song", "go back", "volta", "volta à anterior", "música anterior",
        "précédent", "la précédente", "reviens à la précédente",
    )

    @Test fun restart() = assertControl(
        MediaAction.RESTART,
        "repite la canción", "repite", "desde el inicio", "empieza de nuevo", "restart", "play it again",
        "from the beginning", "repeat this song", "repete a música", "recomeça", "recommence", "rejoue la chanson",
        "depuis le début",
    )

    @Test fun volumeUp() = assertControl(
        MediaAction.VOLUME_UP,
        "sube el volumen", "más volumen", "más fuerte", "súbele", "turn it up", "turn up the volume",
        "volume up", "louder", "aumenta o volume", "mais alto", "monte le son", "plus fort", "augmente le volume",
    )

    @Test fun volumeDown() = assertControl(
        MediaAction.VOLUME_DOWN,
        "baja el volumen", "menos volumen", "más bajo", "bájale", "turn it down", "turn down the volume",
        "volume down", "quieter", "abaixa o volume", "baisse le son", "moins fort", "baisse le volume",
    )

    @Test fun mute() = assertControl(
        MediaAction.MUTE,
        "silencia", "mutea", "sin sonido", "pon en silencio", "mute", "mute the sound", "silencia o som",
        "sem som", "coupe le son", "mets en sourdine",
    )

    @Test fun unmute() = assertControl(
        MediaAction.UNMUTE,
        "quita el silencio", "activa el sonido", "quita silencio", "unmute", "turn sound on",
        "tira o mudo", "ativa o som", "remets le son", "active le son",
    )

    @Test fun whatIsPlaying() = assertControl(
        MediaAction.WHAT_PLAYING,
        "qué suena", "qué canción es esta", "qué estoy escuchando", "quién canta esto", "what's playing",
        "what song is this", "what is playing now", "que música é essa", "o que está tocando",
        "qu'est-ce qui joue", "quelle est cette chanson", "c'est quoi cette chanson", "qui chante ça",
    )

    @Test fun musicRequestsStayPlayMusic() {
        assertEquals(VoiceCommand.PlayMusic("Queen"), CommandParser.parse("pon música de Queen"))
        assertEquals(VoiceCommand.PlayMusic("Queen"), CommandParser.parse("play Queen"))
        assertEquals(VoiceCommand.PlayMusic(""), CommandParser.parse("play music"))
    }

    @Test fun nextSongWithArtistIsNotControl() {
        val command = CommandParser.parse("pon la canción siguiente de Queen")
        assertFalse(command is VoiceCommand.MediaControl)
        assertTrue(command is VoiceCommand.PlayMusic)
    }

    @Test fun openAppStaysOpenApp() = assertEquals(VoiceCommand.OpenApp("Spotify"), CommandParser.parse("abre Spotify"))

    @Test fun bareWordsAreNotControls() {
        assertNull(CommandParser.parse("otra"))
        assertNull(CommandParser.parse("para"))
        assertNull(CommandParser.parse("sube"))
        assertNull(CommandParser.parse("baja"))
        assertNull(CommandParser.parse("dale"))
    }

    @Test fun mediaControlNeedsNoConfirmation() =
        assertFalse(VoiceCommand.MediaControl(MediaAction.PAUSE).requiresConfirmation())

    @Test fun aiMapsMediaControl() {
        assertEquals(
            VoiceCommand.MediaControl(MediaAction.RESUME),
            AiActionParser.parse("""{"action":"media_control","args":{"action":"resume"}}"""),
        )
        assertEquals(
            VoiceCommand.MediaControl(MediaAction.VOLUME_DOWN),
            AiActionParser.parse("""{"action":"media_control","args":{"action":"VOLUME_DOWN"}}"""),
        )
        assertEquals(
            VoiceCommand.MediaControl(MediaAction.WHAT_PLAYING),
            AiActionParser.interpret("""{"action":"media_control","args":{"action":"what_playing"}}"""),
        )
        assertNull(AiActionParser.parse("""{"action":"media_control","args":{"action":"fly"}}"""))
        assertNull(AiActionParser.parse("""{"action":"media_control","args":{}}"""))
    }

    @Test fun aiKnowsMediaControl() {
        assertTrue("media_control" in AiActionParser.ACTIONS)
        assertTrue("media_control" in AiActionParser.SYSTEM_PROMPT)
        assertTrue(AiActionParser.SYSTEM_PROMPT.contains("dale a continuar a la canción"))
    }
}
