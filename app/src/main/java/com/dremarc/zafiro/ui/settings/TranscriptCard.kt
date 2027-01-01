package com.dremarc.zafiro.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import com.dremarc.zafiro.ui.common.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import com.dremarc.zafiro.ui.common.OutlinedButton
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
import com.dremarc.zafiro.data.voice.TranscriptStore
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.common.MutedText
import com.dremarc.zafiro.ui.common.SectionCard
import com.dremarc.zafiro.ui.theme.Spacing

/** Ajustes → Transcripción: limpieza del texto y correcciones aprendidas, que se pueden ver y borrar. */
@Composable
internal fun TranscriptCard() {
    val context = LocalContext.current
    val store = remember { TranscriptStore.get(context) }
    val corrections by store.corrections.collectAsStateWithLifecycle()
    val artists by store.artists.collectAsStateWithLifecycle()
    var raw by remember { mutableStateOf(store.raw) }
    var artist by remember { mutableStateOf("") }
    var heardText by remember { mutableStateOf("") }
    var meantText by remember { mutableStateOf("") }

    SectionCard(title = tr("Transcripción")) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            MutedText(tr("Zafiro quita «eh» y palabras repetidas, escribe las horas y cantidades con números y, en los dictados, pone mayúscula y punto. Tus nombres, apps y correcciones ayudan al reconocedor. Todo se queda en el teléfono."))
            SwitchRow(
                title = tr("Texto tal cual"),
                subtitle = tr("Sin limpieza: el texto llega como lo dio el reconocedor."),
                checked = raw,
                onCheckedChange = {
                    raw = it
                    store.raw = it
                },
            )
            HorizontalDivider()
            Text(tr("Artistas favoritos"), style = MaterialTheme.typography.titleSmall)
            MutedText(tr("Ayudan a entender sus nombres al pedir música. Se quedan en el teléfono."))
            artists.forEach { name ->
                Row(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    val label = tr("Borrar «{0}»", name)
                    TextButton(
                        onClick = { store.removeArtist(name) },
                        modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = label },
                    ) { Text(tr("Borrar")) }
                }
            }
            OutlinedTextField(value = artist, onValueChange = { artist = it }, label = { Text(tr("Artista")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedButton(
                onClick = {
                    store.addArtist(artist)
                    artist = ""
                },
                enabled = artist.isNotBlank(),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(tr("Añadir artista")) }
            HorizontalDivider()
            Text(tr("Correcciones aprendidas"), style = MaterialTheme.typography.titleSmall)
            OutlinedTextField(value = heardText, onValueChange = { heardText = it }, label = { Text(tr("Lo que oye")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = meantText, onValueChange = { meantText = it }, label = { Text(tr("Lo que querías decir")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedButton(
                onClick = {
                    if (store.addPair(heardText, meantText)) {
                        heardText = ""
                        meantText = ""
                    }
                },
                enabled = heardText.isNotBlank() && meantText.isNotBlank(),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(tr("Añadir corrección")) }
            if (corrections.isEmpty()) {
                MutedText(tr("Aún no hay. Si corriges una palabra de un dictado antes de enviarlo, Zafiro la recuerda."))
            } else {
                MutedText(tr("{0} guardadas (máximo 200).", corrections.size))
                corrections.asReversed().forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("«${item.heard}» → «${item.meant}»", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        val label = tr("Borrar «{0}»", item.heard)
                        TextButton(
                            onClick = { store.remove(item.heard) },
                            modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = label },
                        ) { Text(tr("Borrar")) }
                    }
                }
                OutlinedButton(onClick = store::clear, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(tr("Borrar todas"))
                }
            }
        }
    }
}
