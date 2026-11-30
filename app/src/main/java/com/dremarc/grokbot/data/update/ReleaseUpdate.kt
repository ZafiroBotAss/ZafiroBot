package com.dremarc.grokbot.data.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

data class ReleaseUpdate(
    val versionCode: Long,
    val title: String,
    val url: String,
    val sha256: String?,
    val notes: List<String>,
)

private val BUILD_TAG = Regex("""build-(\d+)""")
private const val DOWNLOAD_PREFIX = "https://github.com/ZafiroBotAss/ZafiroBot/releases/download/"
private const val APK_NAME = "Z4firo.apk"
private val MD_LINK = Regex("""!?\[([^\]]*)\]\([^)]*\)""")

// Los "_" dentro de una palabra (build_tools) se conservan.
private val MD_MARK = Regex("""[*`]|~~|(?<![\p{L}\p{N}_])_+|_+(?![\p{L}\p{N}_])""")

/** La versión más alta con etiqueta `build-<versionCode>` superior a [currentVersion], o null. */
internal fun findUpdate(releasesJson: String, currentVersion: Long): ReleaseUpdate? =
    Json.parseToJsonElement(releasesJson).jsonArray
        .mapNotNull { element ->
            val release = element.jsonObject
            if (release.text("draft") == "true") return@mapNotNull null
            val tag = release.text("tag_name") ?: return@mapNotNull null
            val code = BUILD_TAG.matchEntire(tag)?.groupValues?.get(1)?.toLongOrNull()
                ?: return@mapNotNull null
            val asset = release["assets"]?.jsonArray
                ?.map { it.jsonObject }
                ?.firstOrNull { it.text("name") == APK_NAME }
                ?: return@mapNotNull null
            val url = asset.text("browser_download_url")
                ?.takeIf { it.startsWith(DOWNLOAD_PREFIX) }
                ?: return@mapNotNull null
            ReleaseUpdate(
                versionCode = code,
                title = release.text("name") ?: tag,
                url = url,
                sha256 = asset.text("digest")?.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:"),
                notes = releaseNotes(release.text("body").orEmpty()),
            )
        }
        .filter { it.versionCode > currentVersion }
        .maxByOrNull { it.versionCode }

/** Las líneas "- " del cuerpo del release, sin marcas Markdown. */
private fun releaseNotes(body: String): List<String> =
    body.lines()
        .map { it.trim() }
        .filter { it.startsWith("- ") }
        .map { it.removePrefix("- ").replace(MD_LINK, "$1").replace(MD_MARK, "").trim() }
        .filter { it.isNotEmpty() }

private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
