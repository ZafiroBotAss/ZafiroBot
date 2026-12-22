package com.dremarc.zafiro.domain.routing

import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.ChatMessage
import com.dremarc.zafiro.domain.model.FreeProvider
import com.dremarc.zafiro.domain.model.FreeProviderSettings
import com.dremarc.zafiro.domain.model.Role
import com.dremarc.zafiro.voice.AiActionParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ConnectionsUseTest {
    private val api = AppSettings(apiKey = "k")
    private val both = ActiveConnections(servers = true, canvas = true)

    @Test fun saysWhoUsesTheConnections() {
        val other = api.copy(engine = FreeProvider.GROQ.id, freeAi = mapOf(FreeProvider.GROQ to FreeProviderSettings(listOf("g"))))
        val google = ChatMessage(id = 1, conversationId = "c", role = Role.ASSISTANT, text = ResponseMarks.GOOGLE_HEADER + "x", createdAt = 0)
        assertEquals(ConnectionsUse.API, ConnectionsUse.of(api))
        assertEquals(ConnectionsUse.NO_KEY, ConnectionsUse.of(AppSettings()))
        assertEquals(ConnectionsUse.OTHER_AI, ConnectionsUse.of(other))
        assertEquals(ConnectionsUse.EXTENSIONS, ConnectionsUse.of(api.copy(extensionsEnabled = true)))
        assertEquals(ConnectionsUse.GOOGLE, ConnectionsUse.of(api.copy(googleEnabled = true)))
        assertEquals(ConnectionsUse.GOOGLE, ConnectionsUse.of(api, listOf(google)))
    }

    @Test fun warnsOnlyWhenSomethingActiveIsIgnored() {
        for (use in ConnectionsUse.values()) assertNull(use.warning(ActiveConnections()))
        assertNull(ConnectionsUse.API.warning(both))
        assertNull(ConnectionsUse.EXTENSIONS.warning(ActiveConnections(servers = true)))
        for (use in ConnectionsUse.values().filter { it != ConnectionsUse.API }) assertNotNull(use.warning(both))
    }

    @Test fun voicePlannerNeverUsesConnections() = assertFalse(AiActionParser.plannerSettings(api).connectionsEnabled)
}
