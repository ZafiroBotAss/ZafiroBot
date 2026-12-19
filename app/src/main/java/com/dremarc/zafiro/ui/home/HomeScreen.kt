package com.dremarc.zafiro.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.anim.PiscesLoader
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

@Composable
fun HomeScreen(
    onOpenRadar: () -> Unit,
    onOpenWhatsApp: () -> Unit,
    onOpenUsage: () -> Unit,
    onOpenTerminal: () -> Unit,
    onSuggestion: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tiles = listOf(
        HomeTile(tr("Radar"), tr("Tu día de un vistazo"), Icons.Filled.Schedule, onOpenRadar),
        HomeTile("WhatsApp", tr("Resume y responde"), Icons.Filled.Forum, onOpenWhatsApp),
        HomeTile(tr("Uso"), tr("Tokens y límites"), Icons.Filled.DataUsage, onOpenUsage),
        HomeTile(tr("Terminal"), tr("Linux y herramientas"), Icons.Filled.Terminal, onOpenTerminal),
    )
    val suggestions = remember { homeSuggestions() }
    Column(
        modifier = modifier.fillMaxSize().background(Arena.background)
            .windowInsetsPadding(WindowInsets.statusBars)
            .verticalScroll(rememberScrollState())
            .padding(start = Spacing.screenMargin, end = Spacing.screenMargin, top = Spacing.xl, bottom = HomeBottomPadding),
        verticalArrangement = Arrangement.spacedBy(Spacing.grid * 3),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Box(Modifier.clearAndSetSemantics { }) { PiscesLoader(size = 44.dp, animating = false) }
            Text(
                tr("¿Qué resolvemos hoy?"),
                style = MaterialTheme.typography.displaySmall,
                color = Arena.textPrimary,
                modifier = Modifier.semantics { heading() },
            )
        }
        tiles.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                pair.forEach { HomeTileCard(it, Modifier.weight(1f)) }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            suggestions.forEach { suggestion -> SuggestionChip(suggestion) { onSuggestion(suggestion) } }
        }
    }
}

@Composable
private fun HomeTileCard(tile: HomeTile, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    val label = tile.title + ". " + tile.detail
    Column(
        modifier = modifier.pressScale(source).heightIn(min = 132.dp)
            .clip(Arena.cardShape)
            .background(Arena.card)
            .border(Arena.borderWidth, Arena.border, Arena.cardShape)
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = tile.onClick)
            .semantics(mergeDescendants = true) { contentDescription = label }
            .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(Arena.accentSoft), contentAlignment = Alignment.Center) {
            Icon(tile.icon, contentDescription = null, tint = Arena.accentText, modifier = Modifier.size(24.dp))
        }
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

@Composable
private fun SuggestionChip(text: String, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val shape = MaterialTheme.shapes.extraLarge
    Box(
        Modifier.fillMaxWidth().pressScale(source).heightIn(min = 48.dp)
            .clip(shape)
            .background(Arena.sand)
            .border(Arena.borderWidth, Arena.border, shape)
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Arena.textPrimary, textAlign = TextAlign.Start)
    }
}
