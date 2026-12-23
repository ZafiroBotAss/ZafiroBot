package com.dremarc.zafiro.data.voice

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager

object Headphones {
    private val TYPES = setOf(
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        AudioDeviceInfo.TYPE_HEARING_AID,
        AudioDeviceInfo.TYPE_BLE_HEADSET,
    )

    fun among(types: List<Int>): Boolean = types.any { it in TYPES }

    fun connected(context: Context): Boolean = runCatching {
        val audio = context.getSystemService(AudioManager::class.java)
        among(audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { it.type })
    }.getOrDefault(false)
}
