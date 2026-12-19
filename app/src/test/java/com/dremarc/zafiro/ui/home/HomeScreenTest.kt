package com.dremarc.zafiro.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeScreenTest {
    @Test
    fun suggestionsAreUniqueAndNotBlank() {
        val list = homeSuggestions { it }
        assertEquals(list.toSet().size, list.size)
        assertTrue(list.all { it.isNotBlank() })
    }

    @Test
    fun suggestionsUseTranslator() {
        assertEquals(HomeSuggestionKeys.map { "x$it" }, homeSuggestions { "x$it" })
    }

    @Test
    fun bottomPaddingClearsFloatingTabBar() {
        assertTrue(HomeBottomPadding.value >= 96f)
    }
}
