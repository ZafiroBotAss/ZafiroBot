package com.dremarc.zafiro.data.net

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineModelTest {
    private class Fake(var value: Boolean, var boom: Boolean = false) : OnlineCheck {
        override fun isOnline(): Boolean = if (boom) error("sin permiso") else value
    }

    @Test
    fun startsOfflineUntilRefreshed() {
        val fake = Fake(true)
        val model = OnlineModel(fake)
        assertFalse(model.online.value)
        model.refresh()
        assertTrue(model.online.value)
    }

    @Test
    fun followsCapabilityChangesAndLoss() {
        val model = OnlineModel(Fake(true))
        model.refresh()
        model.onValidated(false)
        assertFalse(model.online.value)
        model.onValidated(true)
        assertTrue(model.online.value)
        model.onLost()
        assertFalse(model.online.value)
    }

    @Test
    fun aFailingCheckCountsAsOffline() {
        val fake = Fake(true)
        val model = OnlineModel(fake)
        model.refresh()
        fake.boom = true
        model.refresh()
        assertFalse(model.online.value)
    }
}
