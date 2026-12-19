package com.dremarc.zafiro.system

enum class ScreenshotFailure { NO_SERVICE, API_TOO_OLD, BLOCKED_APP, SECURE_OR_BLANK, TIMEOUT, FAILED }

sealed class ScreenshotResult {
    class Captured(val jpeg: ByteArray, val width: Int, val height: Int) : ScreenshotResult()
    data class Unavailable(val reason: ScreenshotFailure) : ScreenshotResult()
}

object ScreenCapture {
    const val MAX_WIDTH = 720
    const val MIN_SCREENSHOT_API = 30

    fun canTakeScreenshot(sdkInt: Int): Boolean = sdkInt >= MIN_SCREENSHOT_API

    fun scaledSize(width: Int, height: Int, maxWidth: Int = MAX_WIDTH): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return 0 to 0
        if (width <= maxWidth) return width to height
        val h = (height.toLong() * maxWidth / width).toInt().coerceAtLeast(1)
        return maxWidth to h
    }

    fun samplePoints(width: Int, height: Int, grid: Int = 16): List<Pair<Int, Int>> {
        if (width <= 0 || height <= 0 || grid <= 0) return emptyList()
        val points = ArrayList<Pair<Int, Int>>(grid * grid)
        for (gy in 0 until grid) {
            for (gx in 0 until grid) {
                val x = ((gx + 0.5) * width / grid).toInt().coerceIn(0, width - 1)
                val y = ((gy + 0.5) * height / grid).toInt().coerceIn(0, height - 1)
                points += x to y
            }
        }
        return points
    }

    fun isLikelySecureBlank(samples: IntArray, maxChannel: Int = 12, ratio: Double = 0.98): Boolean {
        if (samples.isEmpty()) return true
        val dark = samples.count { argb ->
            val r = (argb shr 16) and 0xFF
            val g = (argb shr 8) and 0xFF
            val b = argb and 0xFF
            r <= maxChannel && g <= maxChannel && b <= maxChannel
        }
        return dark.toDouble() / samples.size >= ratio
    }
}
