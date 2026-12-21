package com.dremarc.zafiro.ui.common

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.R
import com.dremarc.zafiro.domain.model.FreeProvider

/** Motor que responde; cada uno tiene su glifo monolínea propio (res/drawable/ic_z_*). */
enum class Engine(@DrawableRes val logo: Int) {
    CLAUDE(R.drawable.ic_z_claude),
    GROQ(R.drawable.ic_z_groq),
    GEMINI(R.drawable.ic_z_gemini),
    NVIDIA(R.drawable.ic_z_nvidia),
    OPENROUTER(R.drawable.ic_z_openrouter),
    GROK(R.drawable.ic_z_grok),
    LOCAL(R.drawable.ic_z_local),
    OPENCODE(R.drawable.ic_z_opencode),
    AUTO(R.drawable.ic_z_auto),
}

fun engineOf(provider: FreeProvider): Engine = Engine.valueOf(provider.name)

/** Por el nombre guardado en el registro de uso ("Claude", "Groq"…). */
fun engineNamed(name: String): Engine =
    FreeProvider.values().firstOrNull { it.label.equals(name, ignoreCase = true) }?.let(::engineOf)
        ?: if (name.equals("OpenCode", ignoreCase = true)) Engine.OPENCODE
        else if (name.startsWith("Claude", ignoreCase = true)) Engine.CLAUDE else Engine.AUTO

/**
 * Glifo del motor dentro de una ficha redonda con contorno neón. Son glifos abstractos propios,
 * no las marcas oficiales. Decorativo: el nombre va siempre en texto al lado.
 */
@Composable
fun EngineLogo(engine: Engine, size: Dp = 32.dp, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val auto = engine == Engine.AUTO
    val shape = RoundedCornerShape(size * 0.3f)
    Box(
        modifier.size(size).clip(shape)
            .background(if (auto) colors.primaryContainer else colors.surfaceContainerHighest)
            .border(1.dp, (if (auto) colors.primary else colors.secondary).copy(alpha = 0.55f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(engine.logo),
            contentDescription = null,
            tint = if (auto) colors.onPrimaryContainer else colors.primary,
            modifier = Modifier.size(size * 0.62f),
        )
    }
}
