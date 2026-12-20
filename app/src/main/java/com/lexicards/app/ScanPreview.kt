@file:Suppress("DEPRECATION")
package com.lexicards.app

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.view.*
import android.widget.*
import com.google.mlkit.vision.text.Text

private val ink = Color.rgb(9,23,30)
private val mint = Color.rgb(169,235,210)
private val panel = Color.rgb(24,43,51)
private fun Activity.dp(x:Int) = (resources.displayMetrics.density*x).toInt()
private fun Activity.box(color:Int) = GradientDrawable().apply {
    cornerRadius=dp(16).toFloat()
    setColor(color)
}
private fun Activity.page() = LinearLayout(this).also {
    it.orientation=LinearLayout.VERTICAL
    it.gravity=Gravity.CENTER
    it.setBackgroundColor(ink)
    it.setPadding(dp(16),dp(12),dp(16),dp(16))
    it.fitsSystemWindows=true
    window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    window.decorView.systemUiVisibility=0
    setContentView(it)
}
private fun Activity.label(value:String,size:Float=14f) = TextView(this).apply {
    text=value
    textSize=size
    setTextColor(Color.WHITE)
    setPadding(0,dp(6),0,dp(8))
}
private fun Activity.pill(value:String,primary:Boolean=false,action:()->Unit) = Button(this).apply {
    text=value
    isAllCaps=false
    textSize=14f
    minWidth=0
    minimumWidth=0
    setPadding(dp(10),0,dp(10),0)
    background=box(if(primary)mint else panel)
    setTextColor(if(primary)ink else mint)
    setOnClickListener { action() }
}
internal fun Activity.scanProgress() {
    val root=page()
    root.addView(ProgressBar(this).apply { indeterminateTintList=android.content.res.ColorStateList.valueOf(mint) })
    root.addView(label("Распознаю текст на устройстве…"))
}

internal data class ScanToken(val word:String,val bounds:Rect,val line:Int)
internal fun scanSelection(words:List<ScanToken>,a:Int,b:Int):String {
    val text=words.subList(minOf(a,b),maxOf(a,b)+1).joinToString(" "){it.word}
    return if(a==b) text.trim { !it.isLetterOrDigit() }.ifBlank { text } else text
}

@SuppressLint("ClickableViewAccessibility")
internal fun ImportActivity.showScan(bitmap:Bitmap,result:Text,send:(String,String)->Unit) {
    val lines=result.textBlocks.flatMap { it.lines }
    val words=lines.flatMapIndexed { i,line -> line.elements.mapNotNull { e ->
        e.boundingBox?.let { ScanToken(e.text,it,i) }
    } }
    val root=page()
    val header=LinearLayout(this).apply { gravity=Gravity.CENTER_VERTICAL }
    fun weight()=LinearLayout.LayoutParams(0,-2,1f)
    header.addView(label("Скан текста",22f).apply { setTypeface(typeface,Typeface.BOLD) },weight())
    header.addView(pill("×"){ finish() }.apply {
        background=null; textSize=30f;contentDescription="Закрыть"
    },dp(48),dp(48))
    root.addView(header,-1,-2)
    root.addView(label("Коснись слова или проведи по фразе").apply { setTextColor(Color.LTGRAY) },-1,-2)
    val field=EditText(this).apply {
        hint="Выбери текст на снимке"
        setHintTextColor(Color.LTGRAY)
        setTextColor(Color.WHITE)
        setPadding(dp(14),dp(10),dp(14),dp(10))
        textSize=18f
        maxLines=3
        minHeight=dp(50)
        background=box(panel)
    }
    val overlay=FrameLayout(this)
    val bubble=pill(""){ pronounce(field.text.toString()) }.apply {
        visibility=View.GONE
        maxLines=2
        maxWidth=(resources.displayMetrics.widthPixels*.69f).toInt()
        ellipsize=android.text.TextUtils.TruncateAt.END
        elevation=dp(6).toFloat()
        background=box(panel).apply { setStroke(dp(1),mint) }
        val speaker=getDrawable(android.R.drawable.ic_lock_silent_mode_off)?.mutate()
        speaker?.setTint(mint)
        speaker?.setBounds(0,0,dp(20),dp(20))
        setCompoundDrawables(speaker,null,null,null)
        compoundDrawablePadding=dp(8)
    }
    var revision=0
    field.addTextChangedListener(object:android.text.TextWatcher{
        override fun beforeTextChanged(s:CharSequence?,a:Int,b:Int,c:Int){}
        override fun onTextChanged(s:CharSequence?,a:Int,b:Int,c:Int){}
        override fun afterTextChanged(s:android.text.Editable?){revision++;bubble.visibility=View.GONE}
    })
    var start=-1
    var end=-1
    val preview=object:View(this) {
        val dst=RectF()
        val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        var scale=1f
        fun translateSelection(){
            val query=field.text.toString()
            if(query.length !in 1..100 || end !in words.indices || scanWorker.isShutdown)return
            val token=revision
            val anchor=words[end].bounds
            scanWorker.execute {
                val translation=runCatching { Offline.preview(assets,query) }.getOrNull()
                if(translation.isNullOrBlank())return@execute
                runOnUiThread {
                    if(token!=revision || isFinishing || isDestroyed)return@runOnUiThread
                    bubble.text=translation
                    bubble.contentDescription="Произнести $query. Перевод: $translation"
                    bubble.visibility=View.VISIBLE
                    bubble.post {
                        if(token==revision){
                            bubble.x=(dst.left+anchor.left*scale).coerceIn(0f,(width-bubble.width).coerceAtLeast(0).toFloat())
                            val below=dst.top+anchor.bottom*scale+dp(10)
                            bubble.y=if(below+bubble.height<=height)below
                                else (dst.top+anchor.top*scale-bubble.height-dp(10)).coerceAtLeast(0f)
                        }
                    }
                }
            }
        }
        override fun onDraw(canvas:Canvas) {
            scale=minOf(width.toFloat()/bitmap.width,height.toFloat()/bitmap.height)
            if(scale<=0)return
            val x=(width-bitmap.width*scale)/2
            val y=(height-bitmap.height*scale)/2
            dst.set(x,y,width-x,height-y)
            canvas.save()
            canvas.clipPath(Path().apply { addRoundRect(dst,dp(12).toFloat(),dp(12).toFloat(),Path.Direction.CW) })
            canvas.drawBitmap(bitmap,null,dst,paint)
            paint.style=Paint.Style.STROKE
            paint.color=mint
            paint.strokeWidth=dp(3).toFloat()
            val arm=dp(26).toFloat()
            for(cx in listOf(dst.left,dst.right))for(cy in listOf(dst.top,dst.bottom)){
                canvas.drawLine(cx,cy,if(cx==dst.left)cx+arm else cx-arm,cy,paint)
                canvas.drawLine(cx,cy,cx,if(cy==dst.top)cy+arm else cy-arm,paint)
            }
            paint.style=Paint.Style.FILL
            canvas.translate(x,y)
            canvas.scale(scale,scale)
            val stroke=resources.displayMetrics.density/scale
            for((i,word) in words.withIndex()){
                val r=RectF(word.bounds)
                if(i in minOf(start,end)..maxOf(start,end)){
                    paint.color=0x663ae4a7
                    canvas.drawRoundRect(r,stroke*3,stroke*3,paint)
                    paint.style=Paint.Style.STROKE
                    paint.strokeWidth=stroke*1.6f
                    paint.color=Color.rgb(12,188,132)
                    canvas.drawRoundRect(r,stroke*3,stroke*3,paint)
                    paint.style=Paint.Style.FILL
                    paint.color=mint
                    if(i==minOf(start,end))canvas.drawCircle(r.left,r.top,4*stroke,paint)
                    if(i==maxOf(start,end))canvas.drawCircle(r.right,r.bottom,4*stroke,paint)
                }
            }
            paint.color=Color.WHITE
            canvas.restore()
        }
        override fun onTouchEvent(event:MotionEvent):Boolean {
            if(event.actionMasked==MotionEvent.ACTION_UP){translateSelection();return true}
            if(event.actionMasked!=MotionEvent.ACTION_DOWN && event.actionMasked!=MotionEvent.ACTION_MOVE)return true
            val x=(event.x-dst.left)/scale
            val y=(event.y-dst.top)/scale
            var best=-1
            var distance=dp(14)/scale
            words.forEachIndexed { index,w ->
                val r=w.bounds
                val dx=x-x.coerceIn(r.left.toFloat(),r.right.toFloat())
                val dy=y-y.coerceIn(r.top.toFloat(),r.bottom.toFloat())
                val d=kotlin.math.sqrt(dx*dx+dy*dy)
                if(d<distance){best=index;distance=d}
            }
            if(best<0)return event.actionMasked!=MotionEvent.ACTION_DOWN
            if(event.actionMasked==MotionEvent.ACTION_DOWN || start<0)start=best
            end=best
            field.setText(scanSelection(words,start,end))
            invalidate()
            return true
        }
    }
    preview.contentDescription="Снимок с распознанными словами"
    overlay.addView(preview,-1,-1)
    overlay.addView(bubble,-2,-2)
    root.addView(overlay,LinearLayout.LayoutParams(-1,0,1f))
    val modes=LinearLayout(this).apply { gravity=Gravity.CENTER_VERTICAL;setPadding(0,dp(8),0,dp(8)) }
    modes.addView(label("Выделить",13f),weight())
    modes.addView(pill("Строка"){
        if(end<0)Toast.makeText(this,"Сначала коснись слова",Toast.LENGTH_SHORT).show()
        else {
            val line=words[end].line
            start=words.indexOfFirst { it.line==line }
            end=words.indexOfLast { it.line==line }
            field.setText(lines[line].text)
            preview.invalidate()
        }
    })
    modes.addView(Space(this),dp(8),1)
    modes.addView(pill("Весь текст"){
        start=0;end=words.lastIndex;field.setText(result.text);preview.invalidate()
    })
    root.addView(modes,-1,-2)
    field.setCompoundDrawablesWithIntrinsicBounds(null,null,getDrawable(android.R.drawable.ic_menu_edit)?.mutate()?.apply { setTint(mint) },null)
    root.addView(field,-1,-2)
    val actions=LinearLayout(this).apply { setPadding(0,dp(12),0,0) }
    fun submit(kind:String){
        val value=field.text.toString().trim()
        if(value.isBlank() || (kind=="word" && value.length>100))
            field.error="Выбери слово или короткую фразу"
        else send(value,kind)
    }
    actions.addView(pill("+ Слово",true){ submit("word") },weight())
    actions.addView(Space(this),dp(8),1)
    actions.addView(pill("+ Пример",true){ submit("example") },weight())
    root.addView(actions,-1,-2)
    if(words.isEmpty())field.setText(result.text)
}
