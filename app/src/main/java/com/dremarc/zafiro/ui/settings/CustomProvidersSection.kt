package com.dremarc.zafiro.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import com.dremarc.zafiro.ui.common.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.data.freeai.CatalogProvider
import com.dremarc.zafiro.data.freeai.ProviderCatalog
import com.dremarc.zafiro.data.freeai.cleanProviderName
import com.dremarc.zafiro.data.freeai.hostOf
import com.dremarc.zafiro.data.freeai.normalizeBaseUrl
import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.CustomProvider
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.common.GlassCard
import com.dremarc.zafiro.ui.common.LetterLogo
import com.dremarc.zafiro.ui.common.MutedText
import com.dremarc.zafiro.ui.common.SectionCard
import com.dremarc.zafiro.ui.theme.Spacing
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MAX_RESULTS = 30

/** IA añadidas por el usuario y el buscador para añadir otra. Se guardan con el botón Guardar. */
@Composable
internal fun CustomProvidersSection(
    draft: AppSettings,
    onEdit: ((AppSettings) -> AppSettings) -> Unit,
) {
    val context = LocalContext.current
    val catalog by produceState(initialValue = emptyList<CatalogProvider>()) {
        value = withContext(Dispatchers.IO) {
            runCatching { context.assets.open(ProviderCatalog.ASSET).bufferedReader().use { it.readText() } }
                .map(ProviderCatalog::parse)
                .getOrDefault(emptyList())
        }
    }
    var adding by remember { mutableStateOf(false) }

    fun update(uid: String, transform: (CustomProvider) -> CustomProvider) = onEdit { settings ->
        settings.copy(customProviders = settings.customProviders.map { if (it.uid == uid) transform(it) else it })
    }

    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        draft.customProviders.forEach { provider ->
            CustomProviderFields(
                provider = provider,
                suggestions = catalog.firstOrNull { it.url == provider.url }?.models.orEmpty(),
                onChange = { transform -> update(provider.uid, transform) },
                onRemove = {
                    onEdit { s -> s.copy(customProviders = s.customProviders.filterNot { it.uid == provider.uid }) }
                },
            )
        }
        if (adding) {
            AddProvider(
                catalog = catalog,
                existing = draft.customProviders,
                onAdd = { added ->
                    onEdit { it.copy(customProviders = it.customProviders + added) }
                    adding = false
                },
                onCancel = { adding = false },
            )
        } else {
            Button(onClick = { adding = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Text(tr("Añadir otra IA"), modifier = Modifier.padding(start = Spacing.sm))
            }
        }
    }
}

@Composable
private fun CustomProviderFields(
    provider: CustomProvider,
    suggestions: List<String>,
    onChange: ((CustomProvider) -> CustomProvider) -> Unit,
    onRemove: () -> Unit,
) {
    var open by remember(provider.uid) { mutableStateOf(false) }
    GlassCard(contentPadding = 0.dp) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 72.dp)
                    .clickable(role = Role.Button) { open = !open }
                    .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                LetterLogo(provider.label, size = 44.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(provider.label, style = MaterialTheme.typography.titleMedium)
                    MutedText(hostOf(provider.url))
                }
                Icon(
                    imageVector = if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (open) tr("Ocultar") else tr("Mostrar"),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (open) {
                Column(
                    modifier = Modifier.padding(start = Spacing.lg, end = Spacing.lg, bottom = Spacing.lg),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    KeyDestination(provider.url)
                    SecretField(provider.apiKey) { value -> onChange { it.copy(apiKey = value) } }
                    ModelField(provider.model, suggestions) { value -> onChange { it.copy(model = value) } }
                    SwitchRow(
                        title = tr("Usar en Automático"),
                        subtitle = tr("Después de las IA gratis incluidas. Puede consumir tu saldo."),
                        checked = provider.auto,
                        onCheckedChange = { value -> onChange { it.copy(auto = value) } },
                    )
                    ProviderConnectionTest(provider, listOf(provider.apiKey)) { value -> onChange { it.copy(model = value) } }
                    TextButton(onClick = onRemove, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(tr("Borrar esta IA"), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

/** Primero se elige del catálogo (o personalizada) y luego se piden modelo y clave. */
@Composable
private fun AddProvider(
    catalog: List<CatalogProvider>,
    existing: List<CustomProvider>,
    onAdd: (CustomProvider) -> Unit,
    onCancel: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf<CatalogProvider?>(null) }
    var manual by remember { mutableStateOf(false) }

    SectionCard(title = tr("Añadir otra IA")) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            val choice = picked
            if (choice == null && !manual) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(tr("Buscar proveedor")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                PickRow(tr("Personalizada"), tr("Cualquier servidor compatible con OpenAI")) { manual = true }
                val matches = ProviderCatalog.search(catalog, query)
                matches.take(MAX_RESULTS).forEach { item ->
                    PickRow(item.name, hostOf(item.url)) { picked = item }
                }
                if (matches.size > MAX_RESULTS) {
                    MutedText(tr("Escribe para ver más ({0} en total).", matches.size))
                }
                TextButton(onClick = onCancel, modifier = Modifier.heightIn(min = 48.dp)) { Text(tr("Cancelar")) }
            } else {
                NewProviderForm(choice, existing, onAdd, onBack = { picked = null; manual = false })
            }
        }
    }
}

@Composable
private fun NewProviderForm(
    choice: CatalogProvider?,
    existing: List<CustomProvider>,
    onAdd: (CustomProvider) -> Unit,
    onBack: () -> Unit,
) {
    var name by remember { mutableStateOf(choice?.name.orEmpty()) }
    var url by remember { mutableStateOf(choice?.url.orEmpty()) }
    var model by remember { mutableStateOf("") }
    var key by remember { mutableStateOf("") }

    val cleanName = cleanProviderName(name)
    val baseUrl = normalizeBaseUrl(url)
    val repeated = cleanName != null && existing.any { it.label.equals(cleanName, ignoreCase = true) }

    if (choice == null) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(tr("Nombre")) },
            singleLine = true,
            isError = name.isNotBlank() && cleanName == null,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            label = { Text(tr("URL base")) },
            placeholder = { Text("https://…/v1") },
            singleLine = true,
            isError = url.isNotBlank() && baseUrl == null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
            supportingText = { Text(tr("Solo HTTPS; HTTP únicamente para 127.0.0.1.")) },
            modifier = Modifier.fillMaxWidth(),
        )
    } else {
        Text(choice.name, style = MaterialTheme.typography.titleMedium)
    }
    baseUrl?.let { KeyDestination(it) }
    if (repeated) MutedText(tr("Ya tienes una IA con ese nombre."))
    ModelField(model, choice?.models.orEmpty()) { model = it }
    SecretField(key) { key = it }
    Button(
        onClick = {
            onAdd(
                CustomProvider(
                    uid = UUID.randomUUID().toString(),
                    label = cleanName.orEmpty(),
                    url = baseUrl.orEmpty(),
                    model = model.trim(),
                    apiKey = key.trim(),
                ),
            )
        },
        enabled = cleanName != null && !repeated && baseUrl != null && model.isNotBlank() && key.isNotBlank(),
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
    ) {
        Text(tr("Añadir"))
    }
    MutedText(tr("Después pulsa Guardar."))
    TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) { Text(tr("Volver")) }
}

@Composable
private fun PickRow(title: String, detail: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        LetterLogo(title, size = 36.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            MutedText(detail)
        }
    }
}

/** A dónde viajan la clave y los mensajes: el usuario lo ve antes de guardar. */
@Composable
private fun KeyDestination(url: String) {
    PrivacyNotice(tr("Tu clave y tus mensajes se enviarán a: {0}", hostOf(url)))
}

@Composable
private fun SecretField(value: String, onChange: (String) -> Unit) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text("API key") },
        singleLine = true,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    imageVector = if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = if (visible) tr("Ocultar") else tr("Mostrar"),
                )
            }
        },
        supportingText = { Text(tr("Se guarda cifrada en este dispositivo.")) },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ModelField(model: String, suggestions: List<String>, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = model,
        onValueChange = onChange,
        label = { Text(tr("Modelo")) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
        modifier = Modifier.fillMaxWidth(),
    )
    if (suggestions.isNotEmpty()) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            suggestions.forEach { id ->
                FilterChip(selected = model == id, onClick = { onChange(id) }, label = { Text(id) })
            }
        }
    }
}
