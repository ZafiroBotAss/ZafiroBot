package com.dremarc.zafiro.ui.settings

import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.routing.FeatureExclusions

/** Resultado de aplicar lo editado sobre lo último guardado. */
data class PatchResult(val settings: AppSettings, val notices: List<String>)

/**
 * Aplica sobre [latest] solo los campos que [edited] cambió respecto a [base] (la copia tomada al abrir la pantalla).
 * Lo que esta pantalla no tocó se queda como esté guardado ahora. Si al encender la web se apaga Mi Google
 * (o al revés), lo dice en [PatchResult.notices].
 */
internal fun applyEdits(base: AppSettings, edited: AppSettings, latest: AppSettings): PatchResult {
    fun <T> pick(get: (AppSettings) -> T): T = if (get(edited) != get(base)) get(edited) else get(latest)
    var next = AppSettings(
        apiKey = pick { it.apiKey },
        model = pick { it.model },
        systemPrompt = pick { it.systemPrompt },
        webSearchEnabled = pick { it.webSearchEnabled },
        providerWebSearch = pick { it.providerWebSearch },
        googleEnabled = pick { it.googleEnabled },
        freeAiEnabled = pick { it.freeAiEnabled },
        freeAi = pick { it.freeAi },
        darkTheme = pick { it.darkTheme },
        customProviders = pick { it.customProviders },
        terminalKeys = pick { it.terminalKeys },
        engine = pick { it.engine },
        extensionsEnabled = pick { it.extensionsEnabled },
        connectionsEnabled = pick { it.connectionsEnabled },
        telegramToken = pick { it.telegramToken },
        telegramChatId = pick { it.telegramChatId },
        telegramContacts = pick { it.telegramContacts },
    )
    val notices = mutableListOf<String>()
    val webTurnedOn = edited.webSearchEnabled != base.webSearchEnabled && edited.webSearchEnabled
    val googleTurnedOn = edited.googleEnabled != base.googleEnabled && edited.googleEnabled
    if (googleTurnedOn) {
        FeatureExclusions.afterGoogleOn(next)?.let(notices::add)
        next = next.copy(webSearchEnabled = false, extensionsEnabled = false)
    } else if (webTurnedOn && next.googleEnabled) {
        FeatureExclusions.afterWebSearchOn(next)?.let(notices::add)
        next = next.copy(googleEnabled = false)
    }
    return PatchResult(next, notices)
}
