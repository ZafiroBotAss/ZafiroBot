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
        "detén la canción", "párala", "para la música", "para la canción", "detente la música", "para de sonar",
        "stop the music", "stop music", "para a música", "para de tocar", "arrête la musique",
    )

    @Test fun resume() = assertControl(
        MediaAction.RESUME,
        "continúa la canción", "dale a continuar a la canción", "continúala", "continue the music",
        "reanuda", "reanudar", "sigue la música", "dale play", "dale play a la canción", "quita la pausa",
        "resume", "resume music", "unpause", "continua a música", "reprends", "reprends la musique",
    )

    @Test fun next() = assertControl(
        MediaAction.NEXT,
        "siguiente canción", "la siguiente canción", "pasa a la siguiente canción", "saltar canción",
        "cambia de canción", "otra canción", "pon la siguiente", "next song", "skip this song",
        "próxima música", "passa para a próxima música", "chanson suivante",
    )

    @Test fun previous() = assertControl(
        MediaAction.PREVIOUS,
        "canción anterior", "regresa a la canción anterior", "vuelve a la canción anterior", "pon la anterior",
        "previous song", "música anterior", "volta à música anterior", "chanson précédente",
    )

    @Test fun restart() = assertControl(
        MediaAction.RESTART,
        "repite la canción", "empieza de nuevo la canción", "restart the song", "play it again",
        "repeat this song", "repete a música", "recommence la chanson", "rejoue la chanson",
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

    /** Respuestas a una pregunta de Zafiro: no deben tocar la música. */
    @Test fun ambiguousBareWordsAreNotControls() {
        for (phrase in listOf(
            "continúa", "continua", "sigue", "dale continuar", "repite", "empieza", "empieza de nuevo", "desde el inicio",
            "silencio", "volta", "stop", "next", "skip", "siguiente", "la siguiente", "anterior", "la anterior",
            "regresa", "detente", "detén", "continue", "go back", "restart", "salta", "próxima", "suivante", "arrête",
        )) {
            assertFalse(phrase, CommandParser.parse(phrase) is VoiceCommand.MediaControl)
        }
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
