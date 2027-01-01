package com.dremarc.zafiro.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.RadioButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import com.dremarc.zafiro.voice.ConfirmationLevel
import com.dremarc.zafiro.voice.ConfirmationPolicy
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import com.dremarc.zafiro.ui.common.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import com.dremarc.zafiro.ui.common.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.system.AllowedAppsStore
import com.dremarc.zafiro.system.AppEntry
import com.dremarc.zafiro.system.InstalledApps
import com.dremarc.zafiro.system.SystemBridge
import com.dremarc.zafiro.system.TextNormalizer
import com.dremarc.zafiro.ui.common.MutedText
import com.dremarc.zafiro.ui.common.ShortHelp
import com.dremarc.zafiro.ui.common.SectionCard
import com.dremarc.zafiro.ui.common.ZIcons
import com.dremarc.zafiro.ui.theme.Spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Lista de apps que Zafiro puede controlar por accesibilidad. Vacía por defecto. */
@Composable
internal fun AppControlSection() {
    val context = LocalContext.current
    val store = remember { AllowedAppsStore.get(context) }
    val allowed by store.allowed.collectAsStateWithLifecycle()
    val accessibility by SystemBridge.isConnected.collectAsStateWithLifecycle()
    val apps by produceState<List<AppEntry>?>(initialValue = null) {
        value = withContext(Dispatchers.IO) { InstalledApps(context).list() }
    }
    var filter by rememberSaveable { mutableStateOf("") }

    SectionCard(title = tr("Control de apps"), icon = ZIcons.Apps) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            ShortHelp(
                summary = tr("Zafiro solo toca las apps que actives aquí. Bancos y contraseñas nunca."),
                title = tr("Control de apps"),
                details = listOf(
                    tr("Zafiro solo toca las apps que actives aquí. Te muestra y te dice lo que va a hacer; cuánto te pregunta lo eliges en «Nivel de confirmación». Bancos, contraseñas y apps con tus datos personales nunca se pueden activar."),
                    tr("En todos los niveles: solo apps de tu lista, nunca bancos, contraseñas ni navegadores, nada con la pantalla bloqueada, como mucho 8 pasos y 2 minutos, y paro si cambias de app. Lo que parezca enviar, pagar o borrar siempre te lo pregunto con botón."),
                ),
            )
            if (!accessibility) {
                Text(
                    tr("La accesibilidad de Zafiro está apagada. Actívala en Ajustes → Privacidad y seguridad → Accesibilidad."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Text(
                tr("Pídelo por voz, por ejemplo: «en YouTube busca recetas de arroz»."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    ConfirmationLevelCard(store)

    SectionCard(title = tr("Apps permitidas")) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            val list = apps
            if (list == null) {
                Text(tr("Cargando apps…"), style = MaterialTheme.typography.bodyMedium)
                return@Column
            }
            val allowable = remember(list) { list.filter { store.canBeAllowed(it.packageName) } }
            val hidden = list.size - allowable.size
            OutlinedTextField(
                value = filter,
                onValueChange = { filter = it },
                label = { Text(tr("Buscar app")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            val shown = remember(allowable, filter, allowed) {
                val query = TextNormalizer.normalize(filter)
                allowable
                    .filter { query.isEmpty() || TextNormalizer.normalize(it.label).contains(query) }
                    .sortedWith(compareByDescending<AppEntry> { it.packageName.lowercase() in allowed }.thenBy { it.label.lowercase() })
            }
            shown.forEachIndexed { index, app ->
                if (index > 0) HorizontalDivider()
                SwitchRow(
                    title = app.label,
                    checked = app.packageName.lowercase() in allowed,
                    onCheckedChange = { on -> store.setAllowed(app.packageName, on) },
                )
            }
            if (hidden > 0) {
                Text(
                    tr("{0} apps no aparecen porque por seguridad nunca se pueden controlar.", hidden),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (allowed.isNotEmpty()) {
                OutlinedButton(onClick = store::clear, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(tr("Quitar todas"))
                }
            }
        }
    }
}

/** Cuánto pregunta Zafiro al controlar una app. Las protecciones fijas no dependen de esto. */
@Composable
private fun ConfirmationLevelCard(store: AllowedAppsStore) {
    var level by remember { mutableStateOf(store.level) }
    SectionCard(title = tr("Nivel de confirmación")) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            ConfirmationLevel.entries.forEach { option ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .selectable(
                            selected = level == option,
                            role = Role.RadioButton,
                            onClick = {
                                level = option
                                store.level = option
                            },
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    RadioButton(selected = level == option, onClick = null)
                    Column(Modifier.weight(1f)) {
                        Text(ConfirmationPolicy.title(option), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            ConfirmationPolicy.explain(option),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            MutedText(tr("Lo que parezca enviar, pagar o borrar siempre te lo pregunto."))
        }
    }
}
