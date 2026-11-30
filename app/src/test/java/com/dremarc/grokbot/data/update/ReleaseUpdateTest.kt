package com.dremarc.grokbot.data.update

import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReleaseUpdateTest {

    private fun release(
        tag: String,
        url: String = "https://github.com/ZafiroBotAss/ZafiroBot/releases/download/$tag/Z4firo.apk",
        body: String? = null,
    ) =
        """{"tag_name":"$tag","name":"$tag","draft":false,"body":${JsonPrimitive(body)},
            "assets":[{"name":"Z4firo.apk","browser_download_url":"$url","digest":"sha256:abc"}]}"""

    @Test
    fun picksHighestNewerBuild() {
        val json = "[${release("build-3")},${release("build-5")},${release("v9.0")}]"
        val update = findUpdate(json, currentVersion = 2)
        assertEquals(5L, update?.versionCode)
        assertEquals("abc", update?.sha256)
    }

    @Test
    fun ignoresSameOrOlderBuild() {
        assertNull(findUpdate("[${release("build-2")}]", currentVersion = 2))
    }

    @Test
    fun rejectsForeignDownloadUrl() {
        val json = "[${release("build-3", "https://example.com/Z4firo.apk")}]"
        assertNull(findUpdate(json, currentVersion = 2))
    }

    @Test
    fun readsBulletNotesWithoutMarkdown() {
        val body = "## Cambios\r\n- **IA** con `Groq`\r\n- Ver [la guía](https://example.com/a_b)\r\n" +
            "Texto suelto\r\n* otra viñeta\r\n- \r\n- _Nuevo_ build_tools"
        val update = findUpdate("[${release("build-3", body = body)}]", currentVersion = 2)
        assertEquals(listOf("IA con Groq", "Ver la guía", "Nuevo build_tools"), update?.notes)
    }

    @Test
    fun missingBodyGivesNoNotes() {
        val update = findUpdate("[${release("build-3")}]", currentVersion = 2)
        assertEquals(emptyList<String>(), update?.notes)
    }
}
