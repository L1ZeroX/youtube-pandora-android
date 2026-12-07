package io.github.l1zerox.pandora

import org.junit.Assert.*
import org.junit.Test

class BubblePanelLayoutTest {
    private fun layout(w: Int, h: Int, x: Int, y: Int) =
        placeBubblePanel(w, h, BubbleWindowRect(x, y, 68, 68), 340, 500, 8)

    @Test fun panelOpensAboveABottomRightBubbleAndBelowATopBubble() {
        assertEquals(BubbleWindowRect(12, 136, 340, 500), layout(360, 720, 284, 644))
        assertEquals(BubbleWindowRect(8, 84, 340, 500), layout(360, 720, 8, 8))
    }

    @Test fun landscapeUsesTheSideSoTheBodyCanScrollAtFullHeight() {
        val p = layout(800, 320, 700, 126)
        assertEquals(340, p.width)
        assertEquals(304, p.height)
        assertTrue(p.x + p.width + 8 <= 700)
    }

    @Test fun panelAndBubbleStaySeparateAcrossScreenSizesAndAnchors() {
        for ((w,h) in listOf(360 to 760, 760 to 360, 224 to 132, 320 to 480, 720 to 720)) {
            for (x in listOf(0, (w-68)/2, w-68)) for (y in listOf(0, (h-68)/2, h-68)) {
                val p = layout(w,h,x,y)
                assertTrue(p.width > 0 && p.height > 0)
                assertTrue(p.x >= 8 && p.y >= 8 && p.x + p.width <= w-8 && p.y + p.height <= h-8)
                assertTrue(p.x >= x+76 || p.y >= y+76 || p.x+p.width+8 <= x || p.y+p.height+8 <= y)
            }
        }
    }
}
