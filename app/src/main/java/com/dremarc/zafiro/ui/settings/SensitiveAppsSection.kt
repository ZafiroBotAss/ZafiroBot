package com.dremarc.zafiro.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.clickable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.system.AppEntry
import com.dremarc.zafiro.system.InstalledApps
import com.dremarc.zafiro.system.SensitiveAppsStore
import com.dremarc.zafiro.system.TextNormalizer
import com.dremarc.zafiro.ui.common.HorizontalDivider
import com.dremarc.zafiro.ui.common.MutedText
import com.dremarc.zafiro.ui.common.OutlinedButton
import com.dremarc.zafiro.ui.common.SectionCard
import com.dremarc.zafiro.ui.common.ZIcons
import com.dremarc.zafiro.ui.theme.Spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Apps (bancos, billeteras) delante de las cuales Zafiro no lee la pantalla ni toca nada. Solo se guardan paquetes. */
@Composable
internal fun SensitiveAppsSection() {
    val context = LocalContext.current
    val store = remember { SensitiveAppsStore.get(context) }
    val listed by store.list.collectAsStateWithLifecycle()
    val apps by produceState<List<AppEntry>?>(initialValue = null) {
        value = withContext(Dispatchers.IO) { InstalledApps(context).list() }
    }
    val scope = rememberCoroutineScope()
    var picking by rememberSaveable { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf("") }

    SectionCard(title = tr("Apps sensibles"), icon = ZIcons.Accessibility) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            MutedText(tr("Mientras una de estas apps esté abierta, Zafiro no lee la pantalla ni toca nada. Se reanuda al salir."))
            MutedText(tr("Ojo: algunos bancos no se abren si hay cualquier servicio de accesibilidad activo. Este modo no puede cambiarlo."))
            val labels = remember(apps) { apps.orEmpty().associate { it.packageName.lowercase() to it.label } }
            val sorted = remember(listed, labels) { listed.sortedBy { (labels[it] ?: it).lowercase() } }
            if (sorted.isEmpty()) {
                MutedText(tr("No hay ninguna app en la lista."))
            }
            sorted.forEachIndexed { index, pkg ->
                if (index > 0) HorizontalDivider()
                val name = labels[pkg] ?: pkg
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    val remove = tr("Quitar {0}", name)
                    OutlinedButton(
                        onClick = { store.remove(pkg) },
                        modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = remove },
                    ) { Text(tr("Quitar")) }
                }
            }
            OutlinedButton(onClick = { picking = !picking }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(tr("Añadir app"))
            }
            if (picking) {
                val installed = apps
                if (installed == null) {
                    Text(tr("Cargando apps…"), style = MaterialTheme.typography.bodyMedium)
                } else {
                    OutlinedTextField(
                        value = filter,
                        onValueChange = { filter = it },
                        label = { Text(tr("Buscar app")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val query = TextNormalizer.normalize(filter)
                    val candidates = remember(installed, listed, query) {
                        installed.filter { it.packageName.lowercase() !in listed }
                            .filter { query.isEmpty() || TextNormalizer.normalize(it.label).contains(query) }
                    }
                    candidates.forEachIndexed { index, app ->
                        if (index > 0) HorizontalDivider()
                        Text(
                            app.label,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable {
                                    store.add(app.packageName)
                                    picking = false
                                    filter = ""
                                }
                        )
                    }
                }
            }
            OutlinedButton(
                onClick = { scope.launch { store.resetToDetected() } },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(tr("Restaurar las detectadas")) }
        }
    }
}
