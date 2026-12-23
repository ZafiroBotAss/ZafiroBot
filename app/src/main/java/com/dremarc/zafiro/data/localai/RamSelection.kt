package com.dremarc.zafiro.data.localai

data class PhoneState(
    val running: Set<String>,
    val foreground: Set<String>?,
    val audio: Set<String>?,
)

object RamSelection {
    private val PACKAGE = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")

    private val ALWAYS = setOf(
        "android",
        "moe.shizuku.privileged.api",
        "com.whatsapp",
        "com.whatsapp.w4b",
        "org.telegram.messenger",
        "org.telegram.messenger.web",
        "org.thoughtcrime.securesms",
        "com.facebook.orca",
        "com.facebook.mlite",
        "com.discord",
        "com.viber.voip",
        "jp.naver.line.android",
        "com.tencent.mm",
        "com.google.android.apps.messaging",
        "com.google.android.dialer",
        "com.android.dialer",
        "com.android.phone",
        "com.android.mms",
        "com.google.android.deskclock",
        "com.android.deskclock",
        "com.sec.android.app.clockpackage",
    )

    private val HINTS = listOf(
        "whatsapp", "telegram", "messenger", "messaging", ".mms", ".sms", "dialer", "incallui",
        "deskclock", "clock", "alarm", "inputmethod", "keyboard", "launcher", "shizuku",
    )

    fun isValidPackage(name: String): Boolean = name.length <= 255 && PACKAGE.matches(name)

    fun needsMemory(available: Long, needed: Long): Boolean = available < needed

    fun isProtected(name: String, protectedPackages: Set<String>): Boolean {
        val pkg = name.lowercase()
        return name in protectedPackages || pkg in ALWAYS || HINTS.any { it in pkg }
    }

    fun select(
        closable: Set<String>,
        never: Set<String>,
        protectedPackages: Set<String>,
        state: PhoneState,
    ): List<String> {
        val foreground = state.foreground ?: return emptyList()
        val audio = state.audio ?: return emptyList()
        return closable.filter {
            isValidPackage(it) && it in state.running && it !in never && it !in foreground && it !in audio &&
                !isProtected(it, protectedPackages)
        }.sorted()
    }
}

object ShellOutput {
    private val RECORD = Regex("ActivityRecord\\{\\S+ u\\d+ ([A-Za-z0-9_.]+)/")
    private val PLAYER = Regex("u/pid:(\\d+)/\\d+\\s+state:started")

    fun running(ps: String): Set<String> = ps.lineSequence()
        .map { it.trim().substringBefore(':') }
        .filter { RamSelection.isValidPackage(it) }
        .toSet()

    fun foreground(activities: String, ownPackage: String): Set<String>? {
        val lines = activities.lines()
        val resumed = lines.filter { "ResumedActivity" in it }
            .mapNotNull { RECORD.find(it)?.groupValues?.get(1) }
            .toSet()
        if (resumed.isEmpty()) return null
        if (resumed.any { it != ownPackage }) return resumed
        val behind = lines.filter { "Hist " in it }
            .mapNotNull { RECORD.find(it)?.groupValues?.get(1) }
            .firstOrNull { it != ownPackage }
        return resumed + listOfNotNull(behind)
    }

    fun audioUids(audio: String): Set<Int>? {
        if ("players:" !in audio && "AudioPlaybackConfiguration" !in audio) return null
        return PLAYER.findAll(audio).mapNotNull { it.groupValues[1].toIntOrNull() }.toSet()
    }
}
