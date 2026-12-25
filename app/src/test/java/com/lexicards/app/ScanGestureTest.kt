package com.lexicards.app

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="w390dp-h844dp-mdpi")
class ScanGestureTest {
    private fun all(view:View):List<View> = listOf(view)+if(view is ViewGroup)
        (0 until view.childCount).flatMap { all(view.getChildAt(it)) } else emptyList()

    @Test fun pinchPreservesEditedTextAndResetRestoresHitTesting(){
        val controller=Robolectric.buildActivity(ScanActivity::class.java,Intent().putExtra("pick",true)).create()
        val activity=controller.get()
        val image=Bitmap.createBitmap(400,400,Bitmap.Config.ARGB_8888)
        activity.showTokens(image,listOf(ScanToken("charge",Rect(175,175,225,225),0)),listOf("charge"),"charge"){_,_->}
        val content=requireNotNull(activity.findViewById<ViewGroup>(android.R.id.content))
        content.measure(View.MeasureSpec.makeMeasureSpec(390,View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(844,View.MeasureSpec.EXACTLY))
        content.layout(0,0,390,844)
        val children=all(content)
        val view=children.single { it.contentDescription=="Снимок с распознанными словами" }
        val field=children.filterIsInstance<EditText>().single()
        val reset=children.single { it.contentDescription=="Сбросить масштаб" }
        val cx=view.width/2f
        val cy=view.height/2f
        assertTrue(cx>=140f)
        var ms=100L
        fun touch(action:Int,vararg xs:Float){
            ms+=20
            val props=Array(xs.size){i->MotionEvent.PointerProperties().apply{id=i;toolType=MotionEvent.TOOL_TYPE_FINGER}}
            val coords=Array(xs.size){i->MotionEvent.PointerCoords().apply{x=xs[i];y=cy;pressure=1f;size=1f}}
            val event=MotionEvent.obtain(100L,ms,action,xs.size,props,coords,0,0,1f,1f,0,0,InputDevice.SOURCE_TOUCHSCREEN,0)
            view.dispatchTouchEvent(event)
            event.recycle()
        }
        field.setText("my edit")
        touch(MotionEvent.ACTION_DOWN,cx)
        touch(MotionEvent.ACTION_POINTER_DOWN or (1 shl 8),cx-36,cx+36)
        for(d in listOf(55,75,95,115,135))touch(MotionEvent.ACTION_MOVE,cx-d,cx+d)
        touch(MotionEvent.ACTION_POINTER_UP or (1 shl 8),cx-135,cx+135)
        touch(MotionEvent.ACTION_UP,cx)
        assertEquals("my edit",field.text.toString())
        assertEquals(View.VISIBLE,reset.visibility)
        touch(MotionEvent.ACTION_DOWN,cx)
        touch(MotionEvent.ACTION_UP,cx)
        assertEquals("charge",field.text.toString())
        reset.performClick()
        assertEquals(View.GONE,reset.visibility)
        field.setText("edited")
        touch(MotionEvent.ACTION_DOWN,cx)
        touch(MotionEvent.ACTION_UP,cx)
        assertEquals("charge",field.text.toString())
        controller.destroy()
    }
}
