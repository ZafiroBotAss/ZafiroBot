package com.dremarc.zafiro.ui.navigation

import com.dremarc.zafiro.ui.common.pencilUnderline
import com.dremarc.zafiro.ui.common.HorizontalDivider
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.common.ZIcons
import com.dremarc.zafiro.ui.theme.Arena

enum class ArenaTab { Home, Chat, Radar, Terminal, Settings }

private val BarHeight = 64.dp

private fun ArenaTab.label(): String = when (this) {
    ArenaTab.Home -> tr("Inicio")
    ArenaTab.Chat -> tr("Chat")
    ArenaTab.Radar -> tr("Radar")
    ArenaTab.Terminal -> tr("Terminal")
    ArenaTab.Settings -> tr("Ajustes")
}

private val ArenaTab.icon: ImageVector
    @Composable get() = when (this) {
        ArenaTab.Home -> Icons.Filled.Home
        ArenaTab.Chat -> Icons.Filled.Forum
        ArenaTab.Radar -> ZIcons.Notifications
        ArenaTab.Terminal -> ZIcons.Terminal
        ArenaTab.Settings -> ZIcons.Settings
    }

/** Barra inferior: una raya a lápiz arriba y la pestaña activa en azul, subrayada. */
@Composable
fun ArenaTabBar(
    selected: ArenaTab,
    onSelect: (ArenaTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        HorizontalDivider()
        Row(
            Modifier.fillMaxWidth().height(BarHeight).selectableGroup(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ArenaTab.entries.forEach { tab ->
                TabItem(tab = tab, selected = tab == selected, onClick = { onSelect(tab) }, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun TabItem(
    tab: ArenaTab,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = tab.label()
    val tint = if (selected) Arena.accentText else Arena.textSecondary
    Column(
        modifier = modifier
            .fillMaxHeight()
            .heightIn(min = 48.dp)
            .selectable(
                selected = selected,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .semantics { contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(tab.icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
        Text(
            text = label,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Clip,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(top = 2.dp).then(if (selected) Modifier.pencilUnderline(tint, overhang = 4.dp) else Modifier),
        )
    }
}
