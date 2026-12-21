package com.dremarc.zafiro.ui.common

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.R
import com.dremarc.zafiro.domain.model.ChatProvider
import com.dremarc.zafiro.domain.model.CustomProvider
import com.dremarc.zafiro.domain.model.FreeProvider

/**
 * Motor que responde. Los servicios externos usan su marca (res/drawable/logo_*, ver THIRD_PARTY.md);
 * [color] true: la marca trae sus colores y no se tiñe. El resto son glifos propios (ic_z_*).
 */
enum class Engine(@DrawableRes val logo: Int, val color: Boolean = false) {
    CLAUDE(R.drawable.logo_claude, color = true),
    GROQ(R.drawable.logo_groq),
    GEMINI(R.drawable.logo_gemini, color = true),
    NVIDIA(R.drawable.logo_nvidia, color = true),
    OPENROUTER(R.drawable.logo_openrouter),
    GROK(R.drawable.logo_grok),
    OPENAI(R.drawable.logo_openai),
    MISTRAL(R.drawable.logo_mistral, color = true),
    DEEPSEEK(R.drawable.logo_deepseek, color = true),
    CEREBRAS(R.drawable.logo_cerebras, color = true),
    LOCAL(R.drawable.ic_z_local),
    OPENCODE(R.drawable.ic_z_opencode),
    AUTO(R.drawable.ic_z_auto),
}

fun engineOf(provider: FreeProvider): Engine = Engine.valueOf(provider.name)

/** Por el nombre guardado en el registro de uso ("Claude", "Groq"…); null: una IA añadida, sin logo propio. */
fun engineNamed(name: String): Engine? =
    FreeProvider.values().firstOrNull { it.label.equals(name, ignoreCase = true) }?.let(::engineOf)
        ?: when {
            name.equals("OpenCode", ignoreCase = true) -> Engine.OPENCODE
            name.startsWith("Claude", ignoreCase = true) -> Engine.CLAUDE
            name.isBlank() -> Engine.AUTO
            else -> null
        }

/** Logo del motor dentro de una ficha redonda. Decorativo: el nombre va siempre en texto al lado. */
@Composable
fun EngineLogo(engine: Engine, size: Dp = 32.dp, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val auto = engine == Engine.AUTO
    LogoFrame(size, auto, modifier) {
        Icon(
            painterResource(engine.logo),
            contentDescription = null,
            tint = when {
                engine.color -> Color.Unspecified
                auto -> colors.onPrimaryContainer
                engine == Engine.LOCAL || engine == Engine.OPENCODE -> colors.primary
                else -> colors.onSurface
            },
            modifier = Modifier.size(size * 0.62f),
        )
    }
}

@Composable
fun ProviderLogo(provider: ChatProvider, size: Dp = 32.dp, modifier: Modifier = Modifier) {
    when (provider) {
        is FreeProvider -> EngineLogo(engineOf(provider), size, modifier)
        is CustomProvider -> LetterLogo(provider.label, size, modifier)
    }
}

/** Logo a partir del nombre de la fuente de una respuesta. */
@Composable
fun NamedLogo(name: String, size: Dp = 32.dp, modifier: Modifier = Modifier) {
    val engine = engineNamed(name)
    if (engine != null) EngineLogo(engine, size, modifier) else LetterLogo(name, size, modifier)
}

/** Inicial para las IA sin logo incluido: no se descarga ninguno. */
@Composable
fun LetterLogo(name: String, size: Dp = 32.dp, modifier: Modifier = Modifier) {
    val letter = name.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar() ?: '?'
    LogoFrame(size, false, modifier) {
        // El tamaño sigue a la ficha, no a la escala de letra: es un dibujo, no texto para leer.
        val fontSize = with(androidx.compose.ui.platform.LocalDensity.current) { (size * 0.5f).toSp() }
        Text(
            letter.toString(),
            style = TextStyle(fontSize = fontSize, fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

@Composable
private fun LogoFrame(size: Dp, auto: Boolean, modifier: Modifier, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(size * 0.3f)
    Box(
        modifier.size(size).clip(shape)
            .background(if (auto) colors.primaryContainer else colors.surfaceContainerHighest)
            .border(1.dp, (if (auto) colors.primary else colors.secondary).copy(alpha = 0.55f), shape),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
