package com.dremarc.zafiro.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenPrimitivesTest {

    private class El(
        override val text: CharSequence? = null,
        override val contentDescription: CharSequence? = null,
        override val isVisible: Boolean = true,
        override val isSensitive: Boolean = false,
        override val className: CharSequence? = "android.widget.TextView",
        override val isClickable: Boolean = false,
        override val isEditable: Boolean = false,
        override val isScrollable: Boolean = false,
        override val boundsInScreen: ScreenRect = ScreenRect(0, 0, 100, 100),
        private val children: List<El> = emptyList(),
    ) : ScreenElementNode {
        override val childCount get() = children.size
        override fun child(index: Int): ScreenElementNode? = children.getOrNull(index)
    }

    @Test
    fun relativeToAbsoluteMatchesOpenAutoGlmSemantics() {
        assertEquals(ScreenPoint(540, 1200), ScreenGeometry.toAbsolute(500, 500, 1080, 2400))
        assertEquals(ScreenPoint(0, 0), ScreenGeometry.toAbsolute(0, 0, 1080, 2400))
        assertEquals(ScreenPoint(1079, 2399), ScreenGeometry.toAbsolute(1000, 1000, 1080, 2400))
        assertEquals(ScreenPoint(1079, 0), ScreenGeometry.toAbsolute(5000, -20, 1080, 2400))
        assertEquals(108, ScreenGeometry.toAbsolute(100, 1080))
        assertEquals(0, ScreenGeometry.toAbsolute(500, 0))
    }

    @Test
    fun absoluteToRelativeRoundsAndClamps() {
        assertEquals(500, ScreenGeometry.toRelative(540, 1080))
        assertEquals(1000, ScreenGeometry.toRelative(1080, 1080))
        assertEquals(1000, ScreenGeometry.toRelative(3000, 1080))
        assertEquals(0, ScreenGeometry.toRelative(-5, 1080))
        assertEquals(ScreenRect(0, 0, 500, 250), ScreenGeometry.toRelative(ScreenRect(0, 0, 540, 600), 1080, 2400))
    }

    @Test
    fun validatesRelativeCoordinatesAndDurations() {
        assertTrue(ScreenGeometry.isValidRelative(0, 1000))
        assertFalse(ScreenGeometry.isValidRelative(-1, 10))
        assertFalse(ScreenGeometry.isValidRelative(10, 1001))
        assertEquals(60_000, ScreenGeometry.clampDuration(999_999))
        assertEquals(400, ScreenGeometry.clampDuration(10, 400, 10_000))
    }

    @Test
    fun scaledSizeKeepsAspectAndMaxWidth() {
        assertEquals(720 to 1600, ScreenCapture.scaledSize(1080, 2400))
        assertEquals(600 to 800, ScreenCapture.scaledSize(600, 800))
        assertEquals(0 to 0, ScreenCapture.scaledSize(0, 800))
        assertEquals(720 to 1, ScreenCapture.scaledSize(100_000, 10))
    }

    @Test
    fun screenshotNeedsApi30() {
        assertFalse(ScreenCapture.canTakeScreenshot(28))
        assertFalse(ScreenCapture.canTakeScreenshot(29))
        assertTrue(ScreenCapture.canTakeScreenshot(30))
    }

    @Test
    fun samplePointsStayInsideImage() {
        val pts = ScreenCapture.samplePoints(720, 1600, grid = 8)
        assertEquals(64, pts.size)
        assertTrue(pts.all { (x, y) -> x in 0 until 720 && y in 0 until 1600 })
        assertTrue(ScreenCapture.samplePoints(0, 10).isEmpty())
    }

    @Test
    fun detectsSecureBlackScreenshots() {
        val black = IntArray(256) { 0xFF000000.toInt() }
        assertTrue(ScreenCapture.isLikelySecureBlank(black))
        assertTrue(ScreenCapture.isLikelySecureBlank(IntArray(0)))
        val nearBlack = IntArray(256) { 0xFF0A0A0A.toInt() }
        assertTrue(ScreenCapture.isLikelySecureBlank(nearBlack))
        val darkTheme = IntArray(256) { if (it % 10 == 0) 0xFFFFFFFF.toInt() else 0xFF000000.toInt() }
        assertFalse(ScreenCapture.isLikelySecureBlank(darkTheme))
        val white = IntArray(256) { 0xFFFFFFFF.toInt() }
        assertFalse(ScreenCapture.isLikelySecureBlank(white))
        val gray = IntArray(256) { 0xFF202020.toInt() }
        assertFalse(ScreenCapture.isLikelySecureBlank(gray))
    }

    @Test
    fun collectsNumberedElementsWithRelativeBoundsAndSkipsPasswords() {
        val root = El(
            className = "android.widget.FrameLayout",
            boundsInScreen = ScreenRect(0, 0, 1000, 2000),
            children = listOf(
                El(text = "Título", boundsInScreen = ScreenRect(0, 0, 1000, 200)),
                El(
                    className = "android.widget.Button",
                    isClickable = true,
                    boundsInScreen = ScreenRect(100, 1800, 500, 1900),
                    children = listOf(El(text = "Enviar", boundsInScreen = ScreenRect(150, 1820, 450, 1880))),
                ),
                El(className = "android.widget.EditText", isEditable = true, isSensitive = true, text = "secreto"),
                El(text = "oculto", isVisible = false),
                El(text = "fuera", boundsInScreen = ScreenRect(0, 3000, 100, 3100)),
                El(className = "android.widget.EditText", isEditable = true, text = "hola", boundsInScreen = ScreenRect(0, 1000, 1000, 1100)),
            ),
        )
        val elements = ScreenElements.collect(root, 1000, 2000)
        assertEquals(listOf("Título", "Enviar", "hola"), elements.map { it.label })
        assertEquals(listOf(1, 2, 3), elements.map { it.index })
        val button = elements[1]
        assertEquals("Button", button.className)
        assertTrue(button.clickable)
        assertEquals(ScreenRect(100, 900, 500, 950), button.bounds)
        assertEquals(300, button.centerX)
        assertEquals(925, button.centerY)
        assertTrue(elements[2].editable)
        assertTrue(elements.none { it.label.contains("secreto") })
    }

    @Test
    fun capsElementCountAndLabelLength() {
        val many = El(
            boundsInScreen = ScreenRect(0, 0, 100, 100),
            children = List(200) { El(text = "x".repeat(300) + it, boundsInScreen = ScreenRect(0, 0, 10, 10)) },
        )
        val elements = ScreenElements.collect(many, 100, 100, maxElements = 10, maxLabel = 20)
        assertEquals(10, elements.size)
        assertTrue(elements.all { it.label.length <= 20 })
        assertTrue(ScreenElements.collect(null, 100, 100).isEmpty())
        assertTrue(ScreenElements.collect(many, 0, 100).isEmpty())
    }

    @Test
    fun formatsListAndFindsElementAtPoint() {
        val elements = listOf(
            ScreenElement(1, "Chat \"Ana\"", "LinearLayout", true, false, true, ScreenRect(0, 100, 1000, 900)),
            ScreenElement(2, "Enviar", "ImageButton", true, false, false, ScreenRect(850, 900, 1000, 1000)),
            ScreenElement(3, "Pequeño", "Button", true, false, false, ScreenRect(400, 400, 600, 500)),
        )
        val text = ScreenElements.format(elements)
        assertEquals(
            "[1] LinearLayout \"Chat 'Ana'\" (500,500) [0,100,1000,900] click,scroll\n" +
                "[2] ImageButton \"Enviar\" (925,950) [850,900,1000,1000] click\n" +
                "[3] Button \"Pequeño\" (500,450) [400,400,600,500] click",
            text,
        )
        assertEquals(1, ScreenElements.format(elements, maxChars = 70).lines().size)
        assertEquals("Pequeño", ScreenElements.elementAt(elements, 500, 450)?.label)
        assertEquals("Enviar", ScreenElements.elementAt(elements, 900, 950)?.label)
        assertNull(ScreenElements.elementAt(elements, 10, 10))
    }
}
