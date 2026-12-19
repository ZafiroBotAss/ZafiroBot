package com.dremarc.zafiro.ui.chat

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dremarc.zafiro.domain.model.Conversation
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.chat.components.DeleteDialog
import com.dremarc.zafiro.ui.chat.components.RenameDialog
import com.dremarc.zafiro.ui.chat.components.dateGroup
import com.dremarc.zafiro.ui.chat.components.filterByTitle
import com.dremarc.zafiro.ui.chat.components.label
import com.dremarc.zafiro.ui.common.ZIcons
import com.dremarc.zafiro.ui.theme.Arena
import com.dremarc.zafiro.ui.theme.Spacing

@Composable
fun ConversationsScreen(
    viewModel: ChatViewModel,
    onOpenConversation: () -> Unit,
    onNewChat: () -> Unit,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val conversations = state.conversations
    var query by rememberSaveable { mutableStateOf("") }
    var marked by rememberSaveable(
        stateSaver = listSaver(save = { it.toList() }, restore = { it.toSet() }),
    ) { mutableStateOf(emptySet<String>()) }
    var selecting by rememberSaveable { mutableStateOf(false) }
    var confirmingMany by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<Conversation?>(null) }
    var deleteTarget by remember { mutableStateOf<Conversation?>(null) }
    val shown = remember(conversations, query) { filterByTitle(conversations, query) }
    val selectedIds = marked.intersect(shown.mapTo(HashSet()) { it.id })

    fun endSelection() {
        selecting = false
        marked = emptySet()
    }

    fun toggle(id: String) {
        marked = if (id in marked) marked - id else marked + id
    }

    BackHandler(enabled = selecting) { endSelection() }

    Column(
        modifier
            .fillMaxSize()
            .background(Arena.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = Spacing.screenMargin),
    ) {
        if (selecting) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = ::endSelection) {
                    Icon(Icons.Filled.Close, contentDescription = tr("Salir de la selección"), tint = Arena.textPrimary)
                }
                Text(
                    tr("{0} elegidas", selectedIds.size),
                    style = MaterialTheme.typography.titleLarge,
                    color = Arena.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = {
                    marked = if (selectedIds.size == shown.size) emptySet() else shown.mapTo(HashSet()) { it.id }
                }) {
                    Icon(Icons.Filled.SelectAll, contentDescription = tr("Elegir todas"), tint = Arena.textPrimary)
                }
                IconButton(onClick = { confirmingMany = true }, enabled = selectedIds.isNotEmpty()) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = tr("Eliminar elegidas"),
                        tint = if (selectedIds.isNotEmpty()) Arena.error else Arena.textSecondary,
                    )
                }
            }
        } else {
            Row(
                Modifier.fillMaxWidth().padding(top = Spacing.lg, bottom = Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBack != null) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Volver"), tint = Arena.textPrimary)
                    }
                }
                Text(
                    tr("Conversaciones"),
                    style = MaterialTheme.typography.headlineMedium,
                    color = Arena.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                if (conversations.size > 1) {
                    IconButton(onClick = { selecting = true }) {
                        Icon(Icons.Filled.Checklist, contentDescription = tr("Elegir varias"), tint = Arena.textSecondary)
                    }
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(CircleShape)
                    .background(Arena.accentFilled)
                    .clickable(role = Role.Button, onClick = {
                        viewModel.newChat()
                        onNewChat()
                    }),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(ZIcons.NewChat, contentDescription = null, tint = Arena.onAccent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(Spacing.sm))
                Text(tr("Nuevo chat"), style = MaterialTheme.typography.labelLarge, color = Arena.onAccent)
            }
        }

        TextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(tr("Buscar chats"), color = Arena.textSecondary) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = Arena.textSecondary) },
            trailingIcon = if (query.isEmpty()) null else {
                {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Filled.Close, contentDescription = tr("Borrar búsqueda"), tint = Arena.textSecondary)
                    }
                }
            },
            singleLine = true,
            shape = Arena.cardShape,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Arena.card,
                unfocusedContainerColor = Arena.card,
                focusedTextColor = Arena.textPrimary,
                unfocusedTextColor = Arena.textPrimary,
                cursorColor = Arena.accentFilled,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Spacing.md)
                .border(Arena.borderWidth, Arena.border, Arena.cardShape),
        )

        if (shown.isEmpty()) {
            Text(
                text = if (conversations.isEmpty()) tr("Aún no tienes conversaciones.") else tr("Ningún chat coincide."),
                style = MaterialTheme.typography.bodyMedium,
                color = Arena.textSecondary,
                modifier = Modifier.padding(vertical = Spacing.lg),
            )
        }

        val haptics = LocalHapticFeedback.current
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(top = Spacing.sm, bottom = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            val now = System.currentTimeMillis()
            shown.groupBy { dateGroup(it.updatedAt, now) }.forEach { (group, chats) ->
                item(key = "grupo-${group.name}") {
                    Text(
                        group.label(),
                        style = MaterialTheme.typography.labelMedium,
                        color = Arena.accentText,
                        modifier = Modifier.padding(start = Spacing.xs, top = Spacing.md, bottom = Spacing.xs),
                    )
                }
                items(chats, key = { it.id }) { conversation ->
                    ConversationCard(
                        conversation = conversation,
                        active = conversation.id == state.activeConversationId,
                        selecting = selecting,
                        marked = conversation.id in selectedIds,
                        onClick = {
                            if (selecting) toggle(conversation.id) else {
                                viewModel.selectConversation(conversation.id)
                                onOpenConversation()
                            }
                        },
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (selecting) toggle(conversation.id) else {
                                selecting = true
                                marked = setOf(conversation.id)
                            }
                        },
                        onRename = { renameTarget = conversation },
                        onDelete = { deleteTarget = conversation },
                    )
                }
            }
        }
    }

    if (confirmingMany && selectedIds.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { confirmingMany = false },
            title = { Text(tr("¿Eliminar {0} conversaciones?", selectedIds.size)) },
            text = { Text(tr("Se borran sus mensajes. No se puede deshacer.")) },
            confirmButton = {
                TextButton(onClick = {
                    confirmingMany = false
                    viewModel.deleteConversations(selectedIds)
                    endSelection()
                }) { Text(tr("Eliminar"), color = Arena.error) }
            },
            dismissButton = { TextButton(onClick = { confirmingMany = false }) { Text(tr("Cancelar")) } },
        )
    }
    renameTarget?.let { target ->
        RenameDialog(
            initialTitle = target.title,
            onConfirm = { newTitle ->
                viewModel.renameConversation(target.id, newTitle)
                renameTarget = null
            },
            onDismiss = { renameTarget = null },
        )
    }
    deleteTarget?.let { target ->
        DeleteDialog(
            title = target.title,
            onConfirm = {
                viewModel.deleteConversation(target.id)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationCard(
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
            .clip(Arena.cardShape)
            .background(if (highlighted) Arena.accentSoft else Arena.card)
            .border(Arena.borderWidth, Arena.border, Arena.cardShape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = tr("Elegir varias"))
            .semantics { if (selecting) selected = marked }
            .heightIn(min = 56.dp)
            .padding(start = if (selecting) Spacing.xs else Spacing.lg, end = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        if (selecting) {
            Checkbox(
                checked = marked,
                onCheckedChange = { onClick() },
                colors = CheckboxDefaults.colors(checkedColor = Arena.accentFilled, checkmarkColor = Arena.onAccent),
            )
        }
        Text(
            text = conversation.title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyLarge,
            color = Arena.textPrimary,
            modifier = Modifier.weight(1f),
        )
        if (!selecting) {
            var menuOpen by remember { mutableStateOf(false) }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = tr("Más opciones"), tint = Arena.textSecondary)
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
