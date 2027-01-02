package com.dremarc.zafiro.ui.chat.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.data.media.AndroidThumbnails
import com.dremarc.zafiro.data.media.ThumbLogic
import com.dremarc.zafiro.domain.model.Attachment
import com.dremarc.zafiro.domain.model.AttachmentInfo
import com.dremarc.zafiro.domain.model.AttachmentKind
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.common.pencilBox
import com.dremarc.zafiro.ui.theme.Arena
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Miniatura de un mensaje enviado, o null (aún cargando / sin fichero / no es imagen) para usar la tarjeta. */
@Composable
internal fun sentThumbnail(info: AttachmentInfo): State<ImageBitmap?> {
    val context = LocalContext.current
    val key = info.thumbKey
    val isImage = info.kind == AttachmentKind.IMAGE
    return produceState<ImageBitmap?>(initialValue = null, key1 = key, key2 = isImage) {
        value = withContext(Dispatchers.IO) {
            val store = AndroidThumbnails.store(context)
            if (ThumbLogic.decide(isImage, key, store.exists(key)) == ThumbLogic.Show.THUMBNAIL) {
                store.fileFor(key!!)?.let { AndroidThumbnails.load(it, THUMB_DECODE_PX)?.asImageBitmap() }
            } else {
                null
            }
        }
    }
}

/** Imagen enviada dentro del mensaje: esquinas redondeadas, alto máximo 160 dp. */
@Composable
internal fun SentThumbnail(info: AttachmentInfo, image: ImageBitmap) {
    Box(Modifier.pencilBox(Arena.textSecondary, Arena.card, seed = info.name.length)) {
        Image(
            bitmap = image,
            contentDescription = tr("Foto: {0}", info.name),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .heightIn(max = 160.dp)
                .widthIn(max = 240.dp)
                .clip(MaterialTheme.shapes.medium),
        )
    }
}

/**
 * Miniatura cuadrada de 72 dp para una foto aún sin enviar; la crea en segundo plano.
 * Si falla la decodificación se dibuja [fallback] (el chip con nombre de siempre).
 */
@Composable
internal fun PendingImageThumb(
    image: Attachment.Image,
    onRemove: () -> Unit,
    fallback: @Composable () -> Unit,
    size: Dp = 72.dp,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val result by produceState<Result<ImageBitmap>?>(initialValue = null, key1 = image.base64) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val store = AndroidThumbnails.store(context)
                val file = store.ensure(ThumbLogic.keyFor(image.base64), image.base64)
                AndroidThumbnails.load(file!!, THUMB_DECODE_PX)!!.asImageBitmap()
            }
        }
    }
    val current = result
    when {
        current == null -> Box(modifier.size(size).semantics { contentDescription = image.name })
        current.isSuccess -> Box(modifier.size(size).clickable(onClick = onRemove)) {
            Image(
                bitmap = current.getOrThrow(),
                contentDescription = tr("Foto: {0}", image.name),
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size).clip(MaterialTheme.shapes.medium),
            )
            Icon(
                Icons.Filled.Close,
                contentDescription = tr("Quitar adjunto"),
                tint = Arena.textPrimary,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(2.dp)
                    .size(20.dp)
                    .background(Arena.card, CircleShape)
                    .padding(3.dp),
            )
        }
        else -> fallback()
    }
}

private const val THUMB_DECODE_PX = ThumbLogic.MAX_SIDE
