package com.dremarc.zafiro.ui.chat.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.FreeProvider
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.theme.Arena
import com.dremarc.zafiro.ui.theme.LocalReduceMotion
import com.dremarc.zafiro.ui.theme.Spacing
import kotlinx.coroutines.launch

private enum class ModelChoice(val icon: ImageVector, val engine: String) {
    Auto(Icons.Filled.AutoAwesome, AppSettings.ENGINE_AUTO),
    ClaudeCode(Icons.Filled.Code, AppSettings.ENGINE_CLAUDE),
    Gemini(Icons.Filled.Language, FreeProvider.GEMINI.name),
    Groq(Icons.Filled.Bolt, FreeProvider.GROQ.name),
}

private fun currentChoice(settings: AppSettings): ModelChoice? =
    ModelChoice.values().firstOrNull { it.engine == settings.engine }

private fun isConfigured(choice: ModelChoice, settings: AppSettings): Boolean = when (choice) {
    ModelChoice.Auto, ModelChoice.ClaudeCode -> true
    ModelChoice.Gemini -> settings.freeAi[FreeProvider.GEMINI]?.apiKey?.isNotBlank() == true
    ModelChoice.Groq -> settings.freeAi[FreeProvider.GROQ]?.apiKey?.isNotBlank() == true
}

@Composable
fun ModelChoiceChip(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val description = tr("Elegir modelo")
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp).semantics { contentDescription = "$description: $label" },
        shape = CircleShape,
        color = Color.Transparent,
        contentColor = Arena.textPrimary,
    ) {
        Row(
            Modifier
                .heightIn(min = 48.dp)
                .padding(start = Spacing.md, end = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(Arena.sand)
                    .padding(start = Spacing.md, end = Spacing.xs, top = Spacing.xs + 2.dp, bottom = Spacing.xs + 2.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        color = Arena.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 120.dp),
                    )
                    Icon(
                        Icons.Filled.ArrowDropDown,
                        contentDescription = null,
                        tint = Arena.textSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArenaModelSheet(
    settings: AppSettings,
    onSelect: (engine: String, model: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val reduce = LocalReduceMotion.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val selected = currentChoice(settings)

    fun close(after: () -> Unit) {
        after()
        if (reduce) {
            onDismiss()
        } else {
            scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = MaterialTheme.shapes.extraLarge.copy(
            bottomStart = androidx.compose.foundation.shape.CornerSize(0.dp),
            bottomEnd = androidx.compose.foundation.shape.CornerSize(0.dp),
        ),
        containerColor = Arena.card,
        contentColor = Arena.textPrimary,
        scrimColor = Arena.textPrimary.copy(alpha = 0.4f),
        tonalElevation = 0.dp,
        dragHandle = {
            Box(
                Modifier
                    .padding(vertical = Spacing.md)
                    .size(width = 40.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(Arena.border.copy(alpha = 0.3f))
                    .semantics { contentDescription = tr("Arrastra para cerrar") },
            )
        },
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = Spacing.screenMargin)
                .padding(bottom = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            Text(
                tr("Elige el modelo"),
                style = MaterialTheme.typography.headlineSmall,
                color = Arena.textPrimary,
                modifier = Modifier.padding(bottom = Spacing.sm),
            )
            ModelChoice.values().forEach { choice ->
                val configured = isConfigured(choice, settings)
                ModelRow(
                    icon = choice.icon,
                    title = choiceTitle(choice),
                    detail = choiceDetail(choice, configured),
                    selected = choice == selected,
                    enabled = configured,
                    onClick = { close { onSelect(choice.engine, null) } },
                )
            }
            Button(
                onClick = { close { onSelect(AppSettings.ENGINE_AUTO, null) } },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = Spacing.md),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Arena.accentFilled,
                    contentColor = Arena.onAccent,
                ),
            ) {
                Text(tr("Usar Auto"), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun choiceTitle(choice: ModelChoice): String = when (choice) {
    ModelChoice.Auto -> tr("Auto")
    ModelChoice.ClaudeCode -> "Claude Code"
    ModelChoice.Gemini -> "Gemini"
    ModelChoice.Groq -> "Groq"
}

@Composable
private fun choiceDetail(choice: ModelChoice, configured: Boolean): String = when {
    !configured -> tr("Añade tu clave en Ajustes → Integración API's")
    choice == ModelChoice.Auto -> tr("Elige la mejor opción para cada pregunta")
    choice == ModelChoice.ClaudeCode -> tr("Respuestas con Claude Code")
    choice == ModelChoice.Gemini -> tr("Tu clave de Gemini")
    else -> tr("Tu clave de Groq")
}

@Composable
private fun ModelRow(
    icon: ImageVector,
    title: String,
    detail: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val shape = MaterialTheme.shapes.large
    val selectedDescription = tr("Elegido")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.5f)
            .clip(shape)
            .background(if (selected) Arena.accentSoft else Color.Transparent)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (selected) Arena.accentText else Arena.textSecondary,
            modifier = Modifier.size(24.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Arena.textPrimary)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = Arena.textSecondary)
        }
        if (selected) {
            Icon(
                Icons.Filled.Check,
                contentDescription = selectedDescription,
                tint = Arena.accentText,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}
