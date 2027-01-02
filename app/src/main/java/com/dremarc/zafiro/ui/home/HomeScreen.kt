package com.dremarc.zafiro.ui.home

import com.dremarc.zafiro.ui.common.pencilUnderline
import com.dremarc.zafiro.ui.common.pencilBox
import com.dremarc.zafiro.ui.common.HorizontalDivider
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Schedule
import com.dremarc.zafiro.ui.common.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.domain.welcome.WelcomeFailure
import com.dremarc.zafiro.domain.welcome.WelcomeState
import com.dremarc.zafiro.domain.welcome.WelcomeStep
import com.dremarc.zafiro.domain.welcome.WelcomeTexts
import com.dremarc.zafiro.ui.welcome.GuideFinishedCard
import com.dremarc.zafiro.ui.welcome.GuideListCard
import com.dremarc.zafiro.ui.welcome.WelcomeFish
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.anim.PiscesLoader
import com.dremarc.zafiro.ui.common.ZIcons
import com.dremarc.zafiro.ui.common.pressScale
import com.dremarc.zafiro.ui.theme.Arena
import com.dremarc.zafiro.ui.theme.Spacing

internal val HomeSuggestionKeys: List<String> = listOf(
    "Resume mis chats de WhatsApp",
    "Revisa mi uso este mes",
    "Explícame algo difícil con un ejemplo",
    "Avisa por WhatsApp que llego tarde",
)

internal fun homeSuggestions(translate: (String) -> String = { tr(it) }): List<String> =
    HomeSuggestionKeys.map(translate)

internal val HomeBottomPadding = 112.dp

private class HomeTile(val title: String, val detail: String, val icon: ImageVector, val onClick: () -> Unit)

/**
 * Inicio: una sola acción principal (hablar), el día de hoy con pendientes y avisos reales de Radar,
 * e ideas. Escribir, Radar y Terminal no se repiten aquí: ya están en la barra inferior.
 */
@Composable
fun HomeScreen(
    onTalk: () -> Unit,
    onOpenPending: () -> Unit,
    onOpenRadar: () -> Unit,
    onOpenWhatsApp: () -> Unit,
    onOpenUsage: () -> Unit,
    onSuggestion: (String) -> Unit,
    loadToday: suspend () -> TodaySummary?,
    modifier: Modifier = Modifier,
    welcome: WelcomeState? = null,
    /** Hay una IA lista: sin ella se ocultan las «Ideas rápidas», que mandan su texto a la IA. */
    aiReady: Boolean = true,
    onGuideStep: (WelcomeStep) -> Unit = {},
    /** Último fallo por paso ([WelcomeProgress.failures], recogido con collectAsState en quien llama). */
    guideFailures: Map<WelcomeStep, WelcomeFailure> = emptyMap(),
    /** «Saltar» en una fila ([WelcomeProgress.skip]). */
    onSkipGuideStep: (WelcomeStep) -> Unit = {},
    /** La persona volvió a tocar una fila: borrar su fallo ([WelcomeProgress.clearFailure]). */
    onClearGuideFailure: (WelcomeStep) -> Unit = {},
    onDismissGuide: () -> Unit = {},
    /** La tarjeta de terminado se vio o se cerró: quitarla ([WelcomeProgress.finishedCardSeen]). */
    onFinishedSeen: () -> Unit = {},
    /** «Ver cómo» de la tarjeta de Qwen: llevar a Ajustes. */
    onOpenSettings: () -> Unit = {},
) {
    val suggestions = remember { homeSuggestions() }
    val today by produceState<TodaySummary?>(initialValue = null, loadToday) { value = loadToday() }
    var showMore by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val guideVisible = welcome?.visible == true
    val finishedShown = welcome?.finishedPending == true && !guideVisible
    // La tarjeta de terminado se va sola la próxima vez que se abre Inicio: al salir de aquí se da por vista.
    DisposableEffect(finishedShown) { onDispose { if (finishedShown) onFinishedSeen() } }
    val notice = tr(WelcomeTexts.SKIP_NOTICE)
    Box(modifier.fillMaxSize()) {
    Column(
        modifier = Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .verticalScroll(rememberScrollState())
            .padding(start = Spacing.screenMargin, end = Spacing.screenMargin, top = Spacing.xl, bottom = HomeBottomPadding),
        verticalArrangement = Arrangement.spacedBy(Spacing.grid * 3),
    ) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            Row(
                Modifier.clearAndSetSemantics { }.pencilUnderline(Arena.textPrimary),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                // Con la lista abierta el pez va más pequeño, para que quepa la lista.
                WelcomeFish(size = if (guideVisible) 40.dp else 56.dp)
                Text("Zafiro", style = MaterialTheme.typography.displaySmall, color = Arena.textPrimary)
            }
            Text(
                tr("¿Qué resolvemos hoy?"),
                style = MaterialTheme.typography.titleMedium,
                color = Arena.textSecondary,
                modifier = Modifier.semantics { heading() },
            )
        }
        homeBlocks(guideVisible, finishedShown, aiReady).forEach { block ->
            when (block) {
                // Con la lista abierta el pez grande se achica para que quepa.
                HomeBlock.TALK -> TalkButton(onTalk, fishSize = if (guideVisible) 104.dp else 208.dp)
                HomeBlock.GUIDE -> welcome?.let { guide ->
                    GuideListCard(
                    state = guide,
                    onStep = { step ->
                        onClearGuideFailure(step)
                        onGuideStep(step)
                    },
                    failures = guideFailures,
                    onSkip = { step ->
                        onClearGuideFailure(step)
                        onSkipGuideStep(step)
                    },
                    onClose = {
                        onDismissGuide()
                        scope.launch { snackbar.showSnackbar(notice) }
                    },
                    )
                }
                HomeBlock.FINISHED -> GuideFinishedCard(
                    showQwen = !aiReady,
                    onDone = onFinishedSeen,
                    onSeeQwen = {
                        onFinishedSeen()
                        onOpenSettings()
                    },
                    onQwenLater = onFinishedSeen,
                )
                HomeBlock.TODAY -> TodayCard(today, onOpenPending, onOpenRadar)
                HomeBlock.IDEAS -> Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Text(
                        tr("Ideas rápidas"),
                        style = MaterialTheme.typography.titleSmall,
                        color = Arena.textSecondary,
                        modifier = Modifier.semantics { heading() },
                    )
                    quickIdeas(suggestions).forEach { suggestion -> SuggestionChip(suggestion) { onSuggestion(suggestion) } }
                }
                HomeBlock.MORE -> Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    MoreToggle(showMore) { showMore = it }
                    if (showMore) {
                        val tiles = HomeTool.entries.map { tool ->
                            when (tool) {
                                HomeTool.WHATSAPP -> HomeTile("WhatsApp", tr("Resume y responde"), Icons.Filled.Forum, onOpenWhatsApp)
                                HomeTool.USAGE -> HomeTile(tr("Uso"), tr("Tokens y límites"), Icons.Filled.DataUsage, onOpenUsage)
                            }
                        }
                        tiles.chunked(2).forEach { pair ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                                pair.forEach { HomeTileCard(it, Modifier.weight(1f)) }
                            }
                        }
                        if (aiReady) moreIdeas(suggestions).forEach { suggestion -> SuggestionChip(suggestion) { onSuggestion(suggestion) } }
                    }
                }
            }
        }
    }
    SnackbarHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = HomeBottomPadding))
    }
}

/** Lo principal de Inicio: un círculo a lápiz con el micrófono. Toda la zona se puede tocar. */
@Composable
private fun TalkButton(onClick: () -> Unit, fishSize: androidx.compose.ui.unit.Dp = 208.dp) {
    val source = remember { MutableInteractionSource() }
    Column(
        Modifier.fillMaxWidth().pressScale(source)
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        PiscesLoader(Modifier.clearAndSetSemantics { }, size = fishSize, animating = false)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Icon(ZIcons.Mic, contentDescription = null, tint = Arena.accentText, modifier = Modifier.size(32.dp))
            Text(tr("Hablar con Zafiro"), style = MaterialTheme.typography.headlineSmall, color = Arena.accentText)
        }
    }
}

/** Hoy: pendientes propios y avisos de Radar. Si no hay nada real, una sola fila compacta. */
@Composable
private fun TodayCard(today: TodaySummary?, onOpenPending: () -> Unit, onOpenRadar: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val onlyRadar = today != null && today.count == 0 && today.undated == 0 && today.alerts > 0
    val onOpen = if (onlyRadar) onOpenRadar else onOpenPending
    val compact = today == null || today.isEmpty
    val tasksLine = when {
        today == null -> tr("Mirando tus pendientes…")
        today.isEmpty -> tr("Nada pendiente para hoy")
        today.count == 0 && today.undated == 0 -> null
        today.count == 0 -> tr("Nada con hora para hoy. {0} sin fecha.", today.undated)
        today.count == 1 -> tr("1 pendiente para hoy: {0}", today.next.orEmpty())
        else -> tr("{0} pendientes para hoy. Lo próximo: {1}", today.count, today.next.orEmpty())
    }
    val alertsLine = when {
        today == null || today.alerts == 0 -> null
        today.alerts == 1 -> tr("1 aviso en Radar: {0}", today.firstAlert.orEmpty())
        else -> tr("{0} avisos en Radar. El primero: {1}", today.alerts, today.firstAlert.orEmpty())
    }
    Row(
        modifier = Modifier.fillMaxWidth().pressScale(source).heightIn(min = if (compact) 56.dp else 72.dp)
            .pencilBox(Arena.textPrimary, Arena.card)
            .clickable(
                interactionSource = source,
                indication = null,
                role = Role.Button,
                onClickLabel = if (onlyRadar) tr("Abrir Radar") else tr("Ver pendientes"),
                onClick = onOpen,
            )
            .semantics(mergeDescendants = true) { }
            .padding(horizontal = Spacing.lg, vertical = if (compact) Spacing.md else Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Icon(Icons.Filled.Schedule, contentDescription = null, tint = Arena.accentText, modifier = Modifier.size(28.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(tr("Hoy"), style = MaterialTheme.typography.titleSmall, color = Arena.textPrimary)
            if (tasksLine != null) {
                Text(tasksLine, style = MaterialTheme.typography.bodyMedium, color = Arena.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (alertsLine != null) {
                Text(alertsLine, style = MaterialTheme.typography.bodyMedium, color = Arena.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = Arena.accentText, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun MoreToggle(expanded: Boolean, onChange: (Boolean) -> Unit) {
    val state = if (expanded) tr("Abierto") else tr("Cerrado")
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .clip(Arena.cardShape)
            .clickable(role = Role.Button) { onChange(!expanded) }
            .semantics { stateDescription = state }
            .padding(horizontal = Spacing.xs, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Column(Modifier.weight(1f)) {
            Text(tr("Más cosas"), style = MaterialTheme.typography.titleSmall, color = Arena.textPrimary)
            Text(tr("WhatsApp, uso y más ideas"), style = MaterialTheme.typography.bodySmall, color = Arena.textSecondary)
        }
        Icon(
            if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
            contentDescription = null,
            tint = Arena.textSecondary,
        )
    }
}

@Composable
private fun HomeTileCard(tile: HomeTile, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    val label = tile.title + ". " + tile.detail
    Column(
        modifier = modifier.pressScale(source).heightIn(min = 120.dp)
            .pencilBox(Arena.textSecondary, Arena.card, seed = tile.title.length)
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = tile.onClick)
            .semantics(mergeDescendants = true) { contentDescription = label }
            .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Icon(tile.icon, contentDescription = null, tint = Arena.accentText, modifier = Modifier.size(28.dp))
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(tile.title, style = MaterialTheme.typography.titleMedium, color = Arena.textPrimary, maxLines = 1)
            Text(
                tile.detail,
                style = MaterialTheme.typography.bodySmall,
                color = Arena.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Idea rápida: una línea del cuaderno con su raya debajo; la flecha dice que se puede tocar. */
@Composable
private fun SuggestionChip(text: String, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Column(
        Modifier.fillMaxWidth().pressScale(source)
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = Spacing.xs, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = Arena.accentText, modifier = Modifier.size(20.dp))
            Text(text, style = MaterialTheme.typography.bodyLarge, color = Arena.textPrimary, modifier = Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = Arena.textSecondary, modifier = Modifier.size(18.dp))
        }
        HorizontalDivider()
    }
}
