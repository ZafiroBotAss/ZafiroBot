package com.dremarc.zafiro.voice

import com.dremarc.zafiro.data.voice.Correction
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SlotFixerTest {
    private fun fixer(
        artists: List<String> = listOf("Milo J", "Karol G", "Duki", "Grupo 5", "Bryan Adams"),
        pairs: List<Correction> = emptyList(),
        roles: Map<String, String> = emptyMap(),
        contacts: List<String> = emptyList(),
        apps: List<Pair<String, String>> = emptyList(),
    ) = SlotFixer(
        artists = { artists },
        pairs = { pairs },
        roles = { roles[it] },
        contactNames = { contacts },
        appList = { apps },
    )

    private fun ready(outcome: SlotOutcome): VoiceCommand = (outcome as SlotOutcome.Ready).command

    @Test
    fun musicSlotIsFixedBySound() = runBlocking {
        assertEquals(VoiceCommand.PlayMusic("Milo J"), ready(fixer().fix(VoiceCommand.PlayMusic("milo jota"))))
        assertEquals(VoiceCommand.PlayMusic("Karol G"), ready(fixer().fix(VoiceCommand.PlayMusic("karol ge"))))
        assertEquals(VoiceCommand.PlayMusic("Duki", "spotify"), ready(fixer().fix(VoiceCommand.PlayMusic("duqui", "spotify"))))
        assertEquals(VoiceCommand.PlayMusic("Grupo 5"), ready(fixer().fix(VoiceCommand.PlayMusic("grupo cinco"))))
    }

    @Test
    fun musicThatIsNotAFavouriteStaysAsHeard() = runBlocking {
        for (heard in listOf("la jota aragonesa", "milo con leche", "queen", "")) {
            assertEquals(VoiceCommand.PlayMusic(heard), ready(fixer().fix(VoiceCommand.PlayMusic(heard))))
        }
    }

    @Test
    fun manualPairsWinOverSound() = runBlocking {
        val pairs = listOf(Correction("nido joy", "Milo J"))
        assertEquals(VoiceCommand.PlayMusic("Milo J"), ready(fixer(pairs = pairs).fix(VoiceCommand.PlayMusic("Nido Joy"))))
    }

    @Test
    fun rolesAnswerBeforeAnythingElse() = runBlocking {
        val fix = fixer(roles = mapOf("mi jefe" to "Carlos Demo"), contacts = listOf("Carla Demo"))
        assertEquals(VoiceCommand.Call("Carlos Demo"), ready(fix.fix(VoiceCommand.Call("mi jefe"))))
        val message = VoiceCommand.SendMessage(MessageChannel.WHATSAPP, "mi jefe", "hola")
        assertEquals(message.copy(contact = "Carlos Demo"), ready(fix.fix(message)))
    }

    @Test
    fun contactsAreFixedBySoundButNeverSilentlyToAnotherPerson() = runBlocking {
        val people = listOf("Jhoselyn Demo", "Luis Demo", "Ana Lopez", "Ana Lopes")
        val fix = fixer(contacts = people)
        assertEquals(VoiceCommand.Call("Jhoselyn Demo"), ready(fix.fix(VoiceCommand.Call("yoselin"))))
        // «luisa» no existe: no se convierte en Luis.
        assertEquals(VoiceCommand.Call("luisa"), ready(fix.fix(VoiceCommand.Call("luisa"))))
        // Dos parecidos: se pregunta.
        val ask = fix.fix(VoiceCommand.Call("ana")) as SlotOutcome.Ask
        assertTrue(ask.options.containsAll(listOf("Ana Lopez", "Ana Lopes")))
        assertEquals(VoiceCommand.Call("Ana Lopes"), ask.rebuild("Ana Lopes"))
    }

    @Test
    fun numbersAndKnownNumbersAreLeftAlone() = runBlocking {
        val fix = fixer(contacts = listOf("Ana Lopez"))
        assertEquals(VoiceCommand.Call("+51 999 000 111"), ready(fix.fix(VoiceCommand.Call("+51 999 000 111"))))
        val withNumber = VoiceCommand.Call("ana", number = "999")
        assertEquals(withNumber, ready(fix.fix(withNumber)))
    }

    @Test
    fun messageBodiesAndOtherCommandsAreNeverTouched() = runBlocking {
        val fix = fixer(contacts = listOf("Milo Demo"), artists = listOf("Milo J"))
        val message = VoiceCommand.SendMessage(MessageChannel.SMS, "milo demo", "pon milo jota y compra milo")
        // El nombre del contacto puede quedar con su forma exacta; el cuerpo del mensaje nunca cambia.
        assertEquals("pon milo jota y compra milo", (ready(fix.fix(message)) as VoiceCommand.SendMessage).text)
        for (other in listOf(VoiceCommand.WebSearch("milo jota"), VoiceCommand.Navigate("milo jota"), VoiceCommand.SetTimer(60, "milo jota"))) {
            assertEquals(other, ready(fix.fix(other)))
        }
    }

    @Test
    fun appIsFixedOnlyWhenTheNormalSearchFails() = runBlocking {
        val apps = listOf("Termux" to "com.termux", "Spotify" to "com.spotify.music", "Kwai" to "com.kwai.video")
        // La búsqueda normal de apps ya entiende «termucs»: no se toca.
        assertEquals(VoiceCommand.OpenApp("termucs"), ready(fixer(apps = apps).fix(VoiceCommand.OpenApp("termucs"))))
        // «cuai» no la encuentra la búsqueda normal, pero suena igual que Kwai.
        assertEquals(VoiceCommand.OpenApp("Kwai"), ready(fixer(apps = apps).fix(VoiceCommand.OpenApp("cuai"))))
        assertEquals(VoiceCommand.OpenApp("spotify"), ready(fixer(apps = apps).fix(VoiceCommand.OpenApp("spotify"))))
        assertEquals(VoiceCommand.OpenApp("zzzz"), ready(fixer(apps = apps).fix(VoiceCommand.OpenApp("zzzz"))))
    }

    @Test
    fun answerToAQuestionPicksByNumberYesOrSound() {
        val options = listOf("Ana Lopez", "Ana Lopes")
        assertEquals(NameAnswer.Picked("Ana Lopes"), NameAnswer.pick("la segunda", options))
        assertEquals(NameAnswer.Picked("Ana Lopez"), NameAnswer.pick("el primero", options))
        assertEquals(NameAnswer.Again, NameAnswer.pick("sí", options))
        assertEquals(NameAnswer.Picked("Ana Lopez"), NameAnswer.pick("sí", listOf("Ana Lopez")))
        assertEquals(NameAnswer.Picked("Ana Lopes"), NameAnswer.pick("ana lopes", options))
        assertEquals(NameAnswer.NotAnAnswer, NameAnswer.pick("pon una canción de queen", options))
    }

    private val phoneApps = listOf("Claude" to "com.claude", "Chrome" to "com.chrome", "Club Penguin" to "com.penguin")

    @Test
    fun heardClubAsksBetweenClaudeAndClubPenguin() = runBlocking {
        val ask = fixer(apps = phoneApps).fix(VoiceCommand.OpenApp("club")) as SlotOutcome.Ask
        assertEquals(listOf("Claude", "Club Penguin"), ask.options)
        assertEquals(VoiceCommand.OpenApp("Claude"), ask.rebuild("Claude"))
        assertEquals(VoiceCommand.OpenApp("Club Penguin"), ask.rebuild("Club Penguin"))
    }

    @Test
    fun heardClubWithOnlyClaudeOpensClaudeAndKnownAppNotInstalledIsLeftForTheClearMessage() = runBlocking {
        val apps = listOf("Claude" to "com.claude", "Chrome" to "com.chrome")
        assertEquals(VoiceCommand.OpenApp("club"), ready(fixer(apps = apps).fix(VoiceCommand.OpenApp("club"))))
        // Instagram no está instalada: no se «corrige» a otra cosa por sonido.
        assertEquals(VoiceCommand.OpenApp("instagram"), ready(fixer(apps = apps).fix(VoiceCommand.OpenApp("instagram"))))
    }

    @Test
    fun songWithMisheardArtistIsFixedOnlyInTheArtistPart() = runBlocking {
        assertEquals(
            VoiceCommand.PlayMusic("Luciérnagas de Milo J"),
            ready(fixer().fix(VoiceCommand.PlayMusic("Luciérnagas de 1000J"))),
        )
        assertEquals(
            VoiceCommand.PlayMusic("Luciérnagas de Milo J", "spotify"),
            ready(fixer().fix(VoiceCommand.PlayMusic("Luciérnagas de milo jota", "spotify"))),
        )
        // Un título con «de» que no acaba en un artista conocido no se toca.
        assertEquals(VoiceCommand.PlayMusic("Lo mejor de la vida"), ready(fixer().fix(VoiceCommand.PlayMusic("Lo mejor de la vida"))))
        assertEquals(VoiceCommand.PlayMusic("Tusa de Queen"), ready(fixer().fix(VoiceCommand.PlayMusic("Tusa de Queen"))))
    }
}
