package com.dremarc.zafiro.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.system.QuickAccess
import com.dremarc.zafiro.ui.common.MutedText
import com.dremarc.zafiro.ui.common.SectionCard
import com.dremarc.zafiro.ui.common.ZIcons
import com.dremarc.zafiro.ui.theme.Spacing

/** Paso 3: mosaico de Ajustes rápidos y pistas para abrir Zafiro con el botón de encendido o el gesto. */
@Composable
internal fun QuickAccessSection(refresh: Int) {
    val context = LocalContext.current
    var tileAdded by remember(refresh) { mutableStateOf(QuickAccess.isTileAdded(context)) }
    var showManualSteps by remember { mutableStateOf(false) }

    PermissionCard(
        title = tr("Mosaico de Ajustes rápidos"),
        icon = ZIcons.Mic,
        enabled = tileAdded,
        description = tr("Baja la barra de notificaciones y toca «Hablar con Zafiro» para abrir el panel de voz desde cualquier pantalla."),
        action = tr("Añadir el mosaico"),
        onClick = {
            val asked = QuickAccess.askToAddTile(context, tr("Hablar con Zafiro")) { added -> tileAdded = added }
            if (!asked) showManualSteps = true
        },
    )

    if (showManualSteps) {
        SectionCard {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                MutedText(
                    tr("Tu Android no deja añadirlo desde la app. Desliza la barra de arriba hacia abajo dos veces, toca el lápiz o «Editar» y arrastra «Hablar con Zafiro» a tus mosaicos.")
                )
            }
        }
    }

    SectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            MutedText(
                tr("Otras formas rápidas: mantén pulsado el icono de Zafiro y elige «Hablar con Zafiro». Si Zafiro es tu asistente predeterminado, busca «botón de encendido» en los ajustes del teléfono y elige abrir el asistente, o desliza desde una esquina inferior. Con el teléfono bloqueado, el panel te pide desbloquear antes de escucharte.")
            )
        }
    }
}
