package com.dremarc.grokbot.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReleaseUpdateTest {

    private fun release(tag: String, url: String = "https://github.com/ZafiroBotAss/ZafiroBot/releases/download/$tag/Z4firo.apk") =
        """{"tag_name":"$tag","name":"$tag","draft":false,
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
}
