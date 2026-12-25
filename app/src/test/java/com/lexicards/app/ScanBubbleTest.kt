package com.lexicards.app

import org.junit.Assert.assertEquals
import org.junit.Test

class ScanBubbleTest {
    @Test fun staysInsideScreen() {
        assertEquals(0, bubbleOffset(-0.2f, 1080, 144))
        assertEquals(936, bubbleOffset(1.2f, 1080, 144))
        assertEquals(0, bubbleOffset(0.5f, 90, 144))
    }

    @Test fun relativePositionSurvivesRotation() {
        assertEquals(468, bubbleOffset(.5f, 1080, 144))
        assertEquals(1128, bubbleOffset(.5f, 2400, 144))
    }
}
