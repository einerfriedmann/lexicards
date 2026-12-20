package com.lexicards.app

import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="mdpi")
class ScanLayoutTest {
    private fun exact(n:Int)=View.MeasureSpec.makeMeasureSpec(n,View.MeasureSpec.EXACTLY)
    @Test fun pinchTracksTheSameWordAndPanStaysBounded(){
        val v=ScanViewport(1000,2000)
        v.resize(300,600)
        val x=v.imageX(120f)
        val y=v.imageY(270f)
        v.transform(120f,270f,150f,300f,3f)
        assertEquals(x,v.imageX(150f),.001f)
        assertEquals(y,v.imageY(300f),.001f)
        v.transform(150f,300f,170f,350f,1f)
        assertEquals(x,v.imageX(170f),.001f)
        assertEquals(y,v.imageY(350f),.001f)
        v.transform(170f,350f,10000f,-10000f,100f)
        assertEquals(8f,v.zoom,0f)
        assertEquals(0f,v.x,.001f)
        assertEquals(2000f,v.imageY(600f),.001f)
        v.reset()
        assertEquals(1f,v.zoom,0f)
        assertEquals(500f,v.imageX(150f),.001f)
    }
    @Test fun resizePreservesZoomAndCenter(){
        val v=ScanViewport(900,1500)
        v.resize(320,480)
        v.transform(160f,240f,160f,240f,4f)
        v.resize(550,250)
        assertEquals(450f,v.imageX(275f),.001f)
        assertEquals(750f,v.imageY(125f),.001f)
        v.transform(275f,125f,260f,130f,.01f)
        assertEquals(1f,v.zoom,0f)
        assertEquals(450f,v.imageX(275f),.001f)
    }
    @Test fun smallWindowsKeepPreviewAndReachableControls(){
        val c=RuntimeEnvironment.getApplication()
        val preview=View(c)
        val buttons=ScanButtons(c,Button(c).apply { text="+ Слово" },Button(c).apply {text="+ Пример"})
        val scroll=ScrollView(c).apply{addView(buttons)}
        val body=ScanBody(c,preview,scroll)
        for(mode in 0..3)for((w,h) in listOf(320 to 510,240 to 320,710 to 263,380 to 195,950 to 580)){
            buttons.mode=mode
            body.measure(exact(w),exact(h));body.layout(0,0,w,h)
            assertTrue(preview.width>0 && preview.height>0)
            assertTrue(preview.right<=scroll.left || preview.bottom<=scroll.top)
            assertTrue(buttons.first.height>=c.px(48))
            assertTrue(buttons.second.right<=scroll.width)
            if(w==710)assertTrue(scroll.left>0)
        }
        buttons.mode=3
        buttons.measure(exact(140),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED))
        assertEquals(LinearLayout.VERTICAL,buttons.orientation)
        assertTrue(buttons.second.measuredHeight>=c.px(64))
    }
}
