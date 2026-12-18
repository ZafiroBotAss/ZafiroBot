package com.dremarc.zafiro.ui.common

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.R
import com.dremarc.zafiro.domain.model.FreeProvider
import com.dremarc.zafiro.ui.theme.GoldGradient
import com.dremarc.zafiro.ui.theme.OnGold

/** Motor que responde; [logo] null es el modo automático, que lleva la marca de la app. */
enum class Engine(@DrawableRes val logo: Int?) {
    CLAUDE(R.drawable.engine_claude),
    GROQ(R.drawable.engine_groq),
    GEMINI(R.drawable.engine_gemini),
    NVIDIA(R.drawable.engine_nvidia),
    OPENROUTER(R.drawable.engine_openrouter),
    GROK(R.drawable.engine_grok),
    OPENCODE(null),
    AUTO(null),
}

fun engineOf(provider: FreeProvider): Engine = Engine.valueOf(provider.name)

/** Por el nombre guardado en el registro de uso ("Claude", "Groq"…). */
fun engineNamed(name: String): Engine =
    FreeProvider.values().firstOrNull { it.label.equals(name, ignoreCase = true) }?.let(::engineOf)
        ?: if (name.equals("OpenCode", ignoreCase = true)) Engine.OPENCODE
        else if (name.startsWith("Claude", ignoreCase = true)) Engine.CLAUDE else Engine.AUTO

/**
 * Logo del motor en un círculo oscuro, igual en tema claro y oscuro. Las marcas son de sus dueños
 * y solo identifican el servicio. Decorativo: el nombre va siempre en texto al lado.
 */
@Composable
fun EngineLogo(engine: Engine, size: Dp = 32.dp, modifier: Modifier = Modifier) {
    val logo = engine.logo
    Box(
        modifier.size(size).clip(CircleShape)
            .then(if (logo == null) Modifier.background(GoldGradient) else Modifier.background(Color(0xFF202024))),
        contentAlignment = Alignment.Center,
    ) {
        if (logo == null) {
            Icon(Icons.Filled.Diamond, contentDescription = null, tint = OnGold, modifier = Modifier.size(size * 0.58f))
        } else {
            Image(painterResource(logo), contentDescription = null, modifier = Modifier.fillMaxSize().padding(size * 0.19f))
        }
    }
}
