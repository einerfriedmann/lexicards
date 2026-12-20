package com.lexicards.app

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import kotlin.math.roundToInt

/** One transform for drawing, hit testing, and positioning translation hints. */
internal class ScanViewport(private val imageW:Int, private val imageH:Int) {
    var zoom=1f
        private set
    var x=0f
        private set
    var y=0f
        private set
    var scale=1f
        private set
    private var w=0
    private var h=0
    fun imageX(screen:Float)=(screen-x)/scale
    fun imageY(screen:Float)=(screen-y)/scale
    private fun bound(offset:Float, room:Float)=if(room>=0) room/2 else offset.coerceIn(room,0f)
    fun resize(width:Int,height:Int){
        if(width<=0 || height<=0)return
        val cx=if(w==0)imageW/2f else imageX(w/2f)
        val cy=if(h==0)imageH/2f else imageY(h/2f)
        w=width; h=height
        place(cx,cy,w/2f,h/2f)
    }
    fun reset(){ zoom=1f; if(w>0)place(imageW/2f,imageH/2f,w/2f,h/2f) }
    fun transform(oldX:Float,oldY:Float,newX:Float,newY:Float,factor:Float){
        if(w==0 || !factor.isFinite() || factor<=0)return
        zoom=(zoom*factor).coerceIn(1f,8f)
        place(imageX(oldX),imageY(oldY),newX,newY)
    }
    private fun place(ix:Float,iy:Float,sx:Float,sy:Float){
        scale=minOf(w.toFloat()/imageW,h.toFloat()/imageH)*zoom
        x=bound(sx-ix*scale,w-imageW*scale)
        y=bound(sy-iy*scale,h-imageH*scale)
    }
}

internal fun Context.px(n:Int)=(n*resources.displayMetrics.density).roundToInt()

/** Keep touch targets at least 48dp. Stack if the actual scaled labels need it. */
internal class ScanButtons(context:Context, val first:Button, val second:Button):LinearLayout(context){
    init { addView(first);addView(second) }
    var mode=0
        set(value){ field=value;requestLayout() }
    override fun onMeasure(widthMeasureSpec:Int,heightMeasureSpec:Int){
        val width=MeasureSpec.getSize(widthMeasureSpec)
        val gap=context.px(8)
        val half=(width-gap)/2
        val size=when(mode){
            1->0
            2->1
            3->2
            else->if(width<context.px(340))0 else if(width>=context.px(480))2 else 1
        }
        val font=14f+size*2
        val target=context.px(48+size*8)
        val buttons=listOf(first,second)
        buttons.forEach {
            it.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP,font)
            if(it.minHeight!=target)it.minHeight=target
            if(it.minimumHeight!=target)it.minimumHeight=target
            it.setPadding(context.px(8),context.px(6),context.px(8),context.px(6))
        }
        val stack=half<context.px(98+size*12) || buttons.any { it.paint.measureText(it.text.toString())+it.paddingLeft+it.paddingRight+context.px(4)>half }
        orientation=if(stack)VERTICAL else HORIZONTAL
        buttons.forEachIndexed { index,button ->
            val lp=button.layoutParams as LayoutParams
            lp.width=if(stack)LayoutParams.MATCH_PARENT else 0
            lp.weight=if(stack)0f else 1f
            lp.height=LayoutParams.WRAP_CONTENT
            lp.leftMargin=if(!stack && index==1)gap else 0
            lp.topMargin=if(stack && index==1)gap else 0
        }
        super.onMeasure(widthMeasureSpec,heightMeasureSpec)
    }
}

/** Measure against the available window, including split screen and the keyboard. */
internal class ScanBody(context:Context,private val photo:View,private val controls:ScrollView):ViewGroup(context){
    init { addView(photo);addView(controls) }
    private var side=false
    private fun exact(value:Int)=MeasureSpec.makeMeasureSpec(value.coerceAtLeast(0),MeasureSpec.EXACTLY)
    override fun onMeasure(widthMeasureSpec:Int,heightMeasureSpec:Int){
        val w=MeasureSpec.getSize(widthMeasureSpec)
        val h=MeasureSpec.getSize(heightMeasureSpec)
        val gap=context.px(10)
        side=w>=context.px(540) && w>h
        if(side){
            val column=(w*0.43f).roundToInt().coerceIn(context.px(264),context.px(420))
            controls.measure(exact(column),exact(h))
            photo.measure(exact(w-column-gap),exact(h))
        }else{
            val maxControls=minOf(h,(h*.64f).roundToInt().coerceAtLeast(context.px(110)))
            controls.measure(exact(w),MeasureSpec.makeMeasureSpec(maxControls,MeasureSpec.AT_MOST))
            photo.measure(exact(w),exact(h-controls.measuredHeight-gap))
        }
        setMeasuredDimension(w,h)
    }
    override fun onLayout(changed:Boolean,l:Int,t:Int,r:Int,b:Int){
        photo.layout(0,0,photo.measuredWidth,photo.measuredHeight)
        controls.layout(width-controls.measuredWidth,height-controls.measuredHeight,width,height)
    }
}
