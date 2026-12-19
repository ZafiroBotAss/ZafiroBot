package com.dremarc.zafiro.system

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.view.Display
import androidx.annotation.RequiresApi
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.Executor
import kotlin.coroutines.resume

internal object ScreenshotTaker {

    @RequiresApi(30)
    suspend fun take(service: AccessibilityService): Bitmap? = suspendCancellableCoroutine { cont ->
        val executor = Executor { it.run() }
        val callback = object : AccessibilityService.TakeScreenshotCallback {
            override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                val buffer = result.hardwareBuffer
                val bitmap = try {
                    Bitmap.wrapHardwareBuffer(buffer, result.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false)
                } catch (_: RuntimeException) {
                    null
                } finally {
                    buffer.close()
                }
                if (cont.isActive) cont.resume(bitmap) else bitmap?.recycle()
            }

            override fun onFailure(errorCode: Int) {
                if (cont.isActive) cont.resume(null)
            }
        }
        try {
            service.takeScreenshot(Display.DEFAULT_DISPLAY, executor, callback)
        } catch (_: RuntimeException) {
            if (cont.isActive) cont.resume(null)
        }
    }

    fun scale(source: Bitmap, maxWidth: Int): Bitmap {
        val (w, h) = ScreenCapture.scaledSize(source.width, source.height, maxWidth)
        if (w == source.width && h == source.height) return source
        val scaled = Bitmap.createScaledBitmap(source, w, h, true)
        if (scaled !== source) source.recycle()
        return scaled
    }
}
