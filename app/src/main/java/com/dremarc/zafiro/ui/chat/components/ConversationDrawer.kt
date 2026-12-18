package com.dremarc.zafiro.ui.chat.components

import com.dremarc.zafiro.ui.common.ZIcons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.Role
import com.dremarc.zafiro.ui.common.glassStroke
import com.dremarc.zafiro.ui.common.pressScale
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.domain.model.Conversation
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.theme.Radius
import com.dremarc.zafiro.ui.theme.GoldGradient
import com.dremarc.zafiro.ui.theme.OnGold
import com.dremarc.zafiro.ui.theme.Spacing
import com.dremarc.zafiro.ui.theme.TextFont
import androidx.compose.ui.text.font.FontWeight

/** Herramienta del grupo inferior del menú: icono y etiqueta en una pastilla compacta. */
private class DrawerTool(val label: String, val icon: ImageVector, val onClick: () -> Unit)

@Composable
fun ConversationDrawer(
    conversations: List<Conversation>,
    activeId: String?,
    onNewChat: () -> Unit,
    onSelect: (String) -> Unit,
    onRename: (Conversation) -> Unit,
    onDelete: (Conversation) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTerminal: () -> Unit,
    onOpenRadar: () -> Unit,
    onOpenWhatsApp: () -> Unit,
    onOpenUsage: () -> Unit,
    onOpenExtensions: () -> Unit,
    onDeleteMany: (Set<String>) -> Unit = {},
    initialSelection: Set<String> = emptySet(),
    /** Con el menú cerrado, Atrás no debe tocar la selección. */
    isOpen: Boolean = true,
) {
    val tools = listOf(
        DrawerTool(tr("Radar"), Icons.Filled.Notifications, onOpenRadar),
        DrawerTool("WhatsApp", Icons.Filled.Forum, onOpenWhatsApp),
        DrawerTool(tr("Uso"), Icons.Filled.DataUsage, onOpenUsage),
        DrawerTool(tr("Extensiones"), Icons.Filled.Extension, onOpenExtensions),
        DrawerTool(tr("Terminal"), Icons.Filled.Terminal, onOpenTerminal),
        DrawerTool(tr("Ajustes"), Icons.Filled.Settings, onOpenSettings),
    )
    var marked by rememberSaveable(
        stateSaver = listSaver(save = { it.toList() }, restore = { it.toSet() }),
    ) { mutableStateOf(initialSelection) }
    var selecting by rememberSaveable { mutableStateOf(initialSelection.isNotEmpty()) }
    var confirming by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(conversations, query) { filterByTitle(conversations, query) }
    // Solo cuentan los chats a la vista: nunca se borra algo que el buscador esconde.
    val selected = marked.intersect(shown.mapTo(HashSet()) { it.id })

    fun endSelection() {
        selecting = false
        marked = emptySet()
    }

    fun toggle(id: String) {
        marked = if (id in marked) marked - id else marked + id
    }
    BackHandler(enabled = selecting && isOpen) { endSelection() }
    // Al cerrar el menú se abandona la selección: al volver no quedan chats marcados sin querer.
    LaunchedEffect(isOpen) { if (!isOpen) endSelection() }

    ModalDrawerSheet(
        modifier = Modifier.width(320.dp),
        drawerShape = RoundedCornerShape(topEnd = Radius.sheet, bottomEnd = Radius.sheet),
        drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        if (selecting) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Spacing.sm, vertical = Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = ::endSelection) {
                    Icon(Icons.Filled.Close, contentDescription = tr("Salir de la selección"))
                }
                Text(
                    tr("{0} elegidas", selected.size),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = {
                    marked = if (selected.size == shown.size) emptySet() else shown.mapTo(HashSet()) { it.id }
                }) {
                    Icon(Icons.Filled.SelectAll, contentDescription = tr("Elegir todas"))
                }
                IconButton(onClick = { confirming = true }, enabled = selected.isNotEmpty()) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = tr("Eliminar elegidas"),
                        tint = if (selected.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline,
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.padding(start = 24.dp, top = 20.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(ZIcons.Gem, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                // La marca va en Manrope: marca nítida a este tamaño.
                Text("Z4firo", style = MaterialTheme.typography.headlineSmall.copy(fontFamily = TextFont, fontWeight = FontWeight.Bold))
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Spacing.lg).clip(MaterialTheme.shapes.medium).background(GoldGradient)
                    .clickable(onClick = onNewChat)
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(ZIcons.NewChat, contentDescription = null, tint = OnGold, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(tr("Nuevo chat"), style = MaterialTheme.typography.labelLarge, color = OnGold)
            }
        }

        if (conversations.size > 3 || query.isNotEmpty()) {
            TextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(tr("Buscar chats")) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = if (query.isEmpty()) null else {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = tr("Borrar búsqueda"))
                        }
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp),
            )
        }

        Row(
            Modifier.fillMaxWidth().padding(start = 28.dp, end = 12.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = tr("Conversaciones"),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).padding(vertical = 14.dp),
            )
            if (!selecting && conversations.size > 1) {
                IconButton(onClick = { selecting = true }) {
                    Icon(
                        Icons.Filled.Checklist,
                        contentDescription = tr("Elegir varias"),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (shown.isEmpty()) {
            Text(
                text = if (conversations.isEmpty()) tr("Aún no tienes conversaciones.") else tr("Ningún chat coincide."),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 8.dp),
            )
        }

        val haptics = LocalHapticFeedback.current
        LazyColumn(modifier = Modifier.weight(1f)) {
            val now = System.currentTimeMillis()
            shown.groupBy { dateGroup(it.updatedAt, now) }.forEach { (group, chats) ->
                item(key = "grupo-${group.name}") {
                    Text(
                        group.label(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 28.dp, top = 12.dp, bottom = 4.dp),
                    )
                }
                items(chats, key = { it.id }) { conversation ->
                    ConversationRow(
                        conversation = conversation,
                        active = conversation.id == activeId,
                        selecting = selecting,
                        marked = conversation.id in selected,
                        onClick = { if (selecting) toggle(conversation.id) else onSelect(conversation.id) },
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (selecting) toggle(conversation.id) else {
                                selecting = true
                                marked = setOf(conversation.id)
                            }
                        },
                        onRename = { onRename(conversation) },
                        onDelete = { onDelete(conversation) },
                    )
                }
            }
        }

        if (!selecting) {
            // Grupo de herramientas en rejilla 3×2: ocupa la mitad de alto que una lista de filas.
            HorizontalDivider(modifier = Modifier.padding(top = 8.dp, bottom = 12.dp))
            Column(
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                tools.chunked(3).forEach { rowTools ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowTools.forEach { tool ->
                            ToolTile(tool = tool, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

    if (confirming && selected.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(tr("¿Eliminar {0} conversaciones?", selected.size)) },
            text = { Text(tr("Se borran sus mensajes. No se puede deshacer.")) },
            confirmButton = {
                TextButton(onClick = {
                    confirming = false
                    onDeleteMany(selected)
                    endSelection()
                }) { Text(tr("Eliminar"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text(tr("Cancelar")) } },
        )
    }
}

@Composable
private fun ToolTile(tool: DrawerTool, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    val shape = MaterialTheme.shapes.large
    Box(
        modifier.heightIn(min = 72.dp).pressScale(source).clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(glassStroke(), shape)
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = tool.onClick),
    ) {
        Column(
            // Solo el ancho: con fillMaxSize la rejilla se comía el menú entero.
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .padding(horizontal = 2.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                tool.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = tool.label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationRow(
    conversation: Conversation,
    active: Boolean,
    selecting: Boolean,
    marked: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val highlighted = if (selecting) marked else active
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .clip(MaterialTheme.shapes.large)
            .background(if (highlighted) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = tr("Elegir varias"))
            .semantics { if (selecting) selected = marked }
            .heightIn(min = 56.dp)
            .padding(start = if (selecting) 4.dp else 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (selecting) Checkbox(checked = marked, onCheckedChange = { onClick() })
        Text(
            text = conversation.title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyLarge,
            color = if (highlighted) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (!selecting) {
            var menuOpen by remember { mutableStateOf(false) }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(
                        Icons.Filled.MoreVert,
                        contentDescription = tr("Más opciones"),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(tr("Renombrar")) },
                        leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onRename()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(tr("Eliminar")) },
                        leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}
