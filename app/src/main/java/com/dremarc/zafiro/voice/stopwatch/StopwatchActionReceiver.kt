package com.dremarc.zafiro.voice.stopwatch

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Botones Pausa/Seguir y Parar de la notificación del cronómetro. */
class StopwatchActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val controller = StopwatchController(context)
        when (intent.action) {
            StopwatchController.ACTION_PAUSE -> controller.pause()
            StopwatchController.ACTION_RESUME -> controller.resume()
            StopwatchController.ACTION_STOP -> controller.stop()
        }
    }
}
