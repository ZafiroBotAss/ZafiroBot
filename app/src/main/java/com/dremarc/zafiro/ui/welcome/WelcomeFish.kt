package com.dremarc.zafiro.ui.welcome

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import com.dremarc.zafiro.ui.anim.PiscesLoader

/**
 * EL pez de toda la guía de bienvenida (pantalla inicial, hoja del micrófono, pista de voz, tarjeta final).
 * Es el único sitio que dibuja el pez: para cambiar el dibujo (p. ej. los guppys del estilo lápiz) basta
 * con reemplazar el cuerpo de esta función. Hoy llama a [PiscesLoader], sin animación y sin texto de voz.
 */
@Composable
fun WelcomeFish(size: Dp, modifier: Modifier = Modifier) {
    Box(modifier.clearAndSetSemantics { }) { PiscesLoader(size = size, animating = false) }
}
