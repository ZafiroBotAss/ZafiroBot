package com.dremarc.zafiro.data.voice

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MicPermissionTest {
    @Test fun permanentOnlyWhenDeniedAndCannotAskAgain() {
        assertTrue(MicPermission.isPermanentlyDenied(granted = false, canAskAgain = false))
        assertFalse(MicPermission.isPermanentlyDenied(granted = false, canAskAgain = true))
        assertFalse(MicPermission.isPermanentlyDenied(granted = true, canAskAgain = false))
    }
}
