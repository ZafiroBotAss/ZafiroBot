package com.dremarc.zafiro.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.File

/** Miniaturas reales: decodifica con inSampleSize, reduce a 256 px y guarda JPEG calidad 70. */
object AndroidThumbnails {

    private val codec = ThumbCodec { base64 ->
        val bytes = Base64.decode(base64, Base64.DEFAULT)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val options = BitmapFactory.Options().apply {
            inSampleSize = ThumbLogic.sampleSize(bounds.outWidth, bounds.outHeight, ThumbLogic.MAX_SIDE)
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return@ThumbCodec null
        val (w, h) = ThumbLogic.targetSize(decoded.width, decoded.height)
        val scaled = if (w != decoded.width || h != decoded.height) Bitmap.createScaledBitmap(decoded, w, h, true) else decoded
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, ThumbLogic.JPEG_QUALITY, out)
        if (scaled !== decoded) scaled.recycle()
        decoded.recycle()
        out.toByteArray()
    }

    @Volatile private var store: ThumbnailStore? = null

    fun store(context: Context): ThumbnailStore =
        store ?: synchronized(this) {
            store ?: ThumbnailStore(ThumbnailStore.dirIn(context.applicationContext.filesDir), codec).also { store = it }
        }

    /** Decodifica el fichero pequeño de la miniatura para mostrarlo; null si falta o está dañado. */
    fun load(file: File, targetPx: Int): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        BitmapFactory.decodeFile(
            file.path,
            BitmapFactory.Options().apply { inSampleSize = ThumbLogic.sampleSize(bounds.outWidth, bounds.outHeight, targetPx) },
        )
    } catch (e: Exception) {
        null
    }
}
