package com.dremarc.zafiro.data.voice

import android.media.AudioDeviceInfo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HeadphonesTest {
    @Test
    fun soloAltavozNoCuentaComoAudifonos() {
        assertFalse(Headphones.among(listOf(AudioDeviceInfo.TYPE_BUILTIN_EARPIECE, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)))
    }

    @Test
    fun cableOBluetoothSiCuentan() {
        assertTrue(Headphones.among(listOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_WIRED_HEADSET)))
        assertTrue(Headphones.among(listOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)))
    }
}
