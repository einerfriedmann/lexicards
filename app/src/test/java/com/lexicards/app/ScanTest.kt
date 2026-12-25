package com.lexicards.app

import android.graphics.Rect
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ScanTest {
    @Test fun scanUsesSamePrimaryMeaningAsEditor(){
        val assets=org.robolectric.RuntimeEnvironment.getApplication().assets
        assertEquals("заряжать",Offline.preview(assets,"Charge"))
        assertEquals("подождать",Offline.preview(assets,"hold on"))
    }
    @Test fun selectInBothDirections(){
        val tokens=listOf("We","can't","wait.").map { ScanToken(it,Rect(),0) }
        assertEquals("can't",scanSelection(tokens,1,1))
        assertEquals("wait",scanSelection(tokens,2,2))
        assertEquals("can't wait.",scanSelection(tokens,2,1))
        assertEquals("We can't wait.",scanSelection(tokens,0,2))
    }
}
