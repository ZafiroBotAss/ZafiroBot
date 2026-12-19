package com.dremarc.zafiro.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.dremarc.zafiro.R

/**
 * Iconos monolínea propios de Zafiro (24 dp, trazo 1.75, extremos redondos), en res/drawable/ic_z_*.
 * Se tiñen con el tema (`tint`), así que sirven donde se espera un [ImageVector].
 */
object ZIcons {
    val Claude: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_z_claude)
    val Gemini: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_z_gemini)
    val Groq: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_z_groq)
    val Nvidia: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_z_nvidia)
    val OpenRouter: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_z_openrouter)
    val OpenCode: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_z_opencode)
    val Grok: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_z_grok)
    val Auto: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_z_auto)
    val TCode: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_z_tcode)
    val Terminal: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_z_terminal)
    val Mic: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_z_mic)
    val Notifications: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_z_bell)
    val Accessibility: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_z_access)
    val Apps: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_z_apps)
    val Settings: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_z_settings)
    val Send: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_z_send)
    val Stop: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_z_stop)
    val NewChat: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_z_newchat)
    val Menu: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_z_menu)
    val Wave: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_z_wave)
    val Gem: ImageVector @Composable get() = ImageVector.vectorResource(R.drawable.ic_z_gem)
}
