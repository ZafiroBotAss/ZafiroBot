package com.dremarc.zafiro.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dremarc.zafiro.data.voice.RoleStore
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.common.MutedText
import com.dremarc.zafiro.ui.common.SectionCard
import com.dremarc.zafiro.ui.theme.Spacing

/** Ajustes → Personas que nombras: «mi jefe» o «mamá» y el nombre que tienen en tus contactos. Solo en el teléfono. */
@Composable
internal fun RolesCard() {
    val context = LocalContext.current
    val store = remember { RoleStore.get(context) }
    val roles by store.roles.collectAsStateWithLifecycle()
    var alias by remember { mutableStateOf("") }
    var contact by remember { mutableStateOf("") }

    SectionCard(title = tr("Personas que nombras")) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            MutedText(tr("Di «mi jefe» o «mamá» y Zafiro sabe a quién llamas. Se queda en el teléfono."))
            roles.forEach { role ->
                Row(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("«${role.alias}» → ${role.contact}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    val label = tr("Borrar «{0}»", role.alias)
                    TextButton(
                        onClick = { store.remove(role.alias) },
                        modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = label },
                    ) { Text(tr("Borrar")) }
                }
            }
            OutlinedTextField(value = alias, onValueChange = { alias = it }, label = { Text(tr("Cómo le dices")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = contact, onValueChange = { contact = it }, label = { Text(tr("Nombre en tus contactos")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedButton(
                onClick = {
                    if (store.add(alias, contact)) {
                        alias = ""
                        contact = ""
                    }
                },
                enabled = alias.isNotBlank() && contact.isNotBlank(),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(tr("Añadir")) }
        }
    }
}
