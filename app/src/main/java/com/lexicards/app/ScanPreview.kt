@file:Suppress("DEPRECATION")
package com.lexicards.app

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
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
    showTokens(bitmap,words,lines.map { it.text },result.text,send)
}

@SuppressLint("ClickableViewAccessibility")
internal fun ImportActivity.showTokens(bitmap:Bitmap,words:List<ScanToken>,lines:List<String>,fullText:String,send:(String,String)->Unit){
    val root=page()
    val prefs=getSharedPreferences("scan-ui",android.content.Context.MODE_PRIVATE)
    val viewport=ScanViewport(bitmap.width,bitmap.height)
    val resetZoom=pill("1×"){}.apply {
        contentDescription="Сбросить масштаб"
        visibility=View.GONE
        minHeight=dp(48);minimumHeight=dp(48)
    }
    val sizing=pill("Aa"){}.apply {
        contentDescription="Размер кнопок"
        minHeight=dp(48);minimumHeight=dp(48)
    }
    val header=LinearLayout(this).apply { gravity=Gravity.CENTER_VERTICAL }
    fun weight()=LinearLayout.LayoutParams(0,-2,1f)
    header.addView(label("Скан текста",19f).apply {
        setTypeface(typeface,Typeface.BOLD)
        maxLines=1;ellipsize=android.text.TextUtils.TruncateAt.END
    },weight())
    header.addView(resetZoom,dp(64),dp(48))
    header.addView(Space(this),dp(5),1)
    header.addView(sizing,dp(52),dp(48))
    header.addView(pill("×"){ finish() }.apply {
        background=null; textSize=30f;contentDescription="Закрыть"
    },dp(48),dp(48))
    root.addView(header,-1,-2)
    val gestureHint=label("1 палец — текст  ·  2 — зум и сдвиг",13f).apply {
        setTextColor(Color.LTGRAY);maxLines=1;ellipsize=android.text.TextUtils.TruncateAt.END
    }
    root.addView(gestureHint,-1,-2)
    root.addOnLayoutChangeListener { _,_,_,_,_,_,_,_,_ ->
        val v=if(root.height<dp(540))View.GONE else View.VISIBLE
        if(gestureHint.visibility!=v)gestureHint.visibility=v
    }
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
    val overlay=FrameLayout(this).apply { isMotionEventSplittingEnabled=false }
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
        val scale get()=viewport.scale
        fun changed(){
            revision++
            bubble.visibility=View.GONE
            resetZoom.visibility=if(viewport.zoom>1.001f)View.VISIBLE else View.GONE
            resetZoom.text=String.format(java.util.Locale.ROOT,"%.1f×",viewport.zoom)
            invalidate()
        }
        override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int){
            viewport.resize(w,h)
            bubble.maxWidth=(w*.85f).toInt()
            revision++;bubble.visibility=View.GONE
        }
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
                            bubble.x=(viewport.x+anchor.left*scale).coerceIn(0f,(width-bubble.width).coerceAtLeast(0).toFloat())
                            val below=viewport.y+anchor.bottom*scale+dp(10)
                            bubble.y=if(below+bubble.height<=height)below
                                else (viewport.y+anchor.top*scale-bubble.height-dp(10)).coerceAtLeast(0f)
                        }
                    }
                }
            }
        }
        override fun onDraw(canvas:Canvas) {
            val x=viewport.x
            val y=viewport.y
            dst.set(x,y,x+bitmap.width*scale,y+bitmap.height*scale)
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
            if(start in words.indices && end in words.indices){
                for(i in minOf(start,end)..maxOf(start,end)){
                    val r=RectF(words[i].bounds)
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
        private var multi=false
        private var oldX=0f
        private var oldY=0f
        private var priorStart=-1
        private var priorEnd=-1
        private var factor=1f
        private val detector=ScaleGestureDetector(context,object:ScaleGestureDetector.SimpleOnScaleGestureListener(){
            override fun onScale(d:ScaleGestureDetector):Boolean{
                factor=d.scaleFactor
                return true
            }
        }).apply { isQuickScaleEnabled=false;isStylusScaleEnabled=false }

        override fun onTouchEvent(event:MotionEvent):Boolean {
            factor=1f
            detector.onTouchEvent(event)
            when(event.actionMasked){
                MotionEvent.ACTION_DOWN->{
                    multi=false
                    priorStart=start;priorEnd=end
                    start=-1;end=-1
                    revision++;bubble.visibility=View.GONE
                    parent.requestDisallowInterceptTouchEvent(true)
                }
                MotionEvent.ACTION_POINTER_DOWN,MotionEvent.ACTION_POINTER_UP->{
                    multi=true
                    start=priorStart;end=priorEnd
                    val skip=if(event.actionMasked==MotionEvent.ACTION_POINTER_UP)event.actionIndex else -1
                    val ids=(0 until event.pointerCount).filter{it!=skip}
                    if(ids.size>=2){
                        oldX=(event.getX(ids[0])+event.getX(ids[1]))/2
                        oldY=(event.getY(ids[0])+event.getY(ids[1]))/2
                    }
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_CANCEL->{
                    start=priorStart;end=priorEnd;invalidate()
                    return true
                }
                MotionEvent.ACTION_UP->{
                    if(!multi){
                        if(start>=0 && end>=0){
                            field.setText(scanSelection(words,start,end))
                            translateSelection()
                        }else { start=priorStart;end=priorEnd }
                    }
                    invalidate()
                    return true
                }
            }
            if(multi){
                if(event.pointerCount>=2 && event.actionMasked==MotionEvent.ACTION_MOVE){
                    val cx=(event.getX(0)+event.getX(1))/2
                    val cy=(event.getY(0)+event.getY(1))/2
                    viewport.transform(oldX,oldY,cx,cy,if(event.pointerCount==2)factor else 1f)
                    oldX=cx;oldY=cy
                    changed()
                }
                return true
            }
            val x=viewport.imageX(event.x)
            val y=viewport.imageY(event.y)
            var best=-1
            var distance=dp(14)/scale
            words.forEachIndexed { index,w ->
                val r=w.bounds
                val dx=x-x.coerceIn(r.left.toFloat(),r.right.toFloat())
                val dy=y-y.coerceIn(r.top.toFloat(),r.bottom.toFloat())
                val d=kotlin.math.sqrt(dx*dx+dy*dy)
                if(d<distance){best=index;distance=d}
            }
            if(best<0)return true
            if(event.actionMasked==MotionEvent.ACTION_DOWN || start<0)start=best
            end=best
            invalidate()
            return true
        }
    }
    preview.contentDescription="Снимок с распознанными словами"
    overlay.addView(preview,-1,-1)
    overlay.addView(bubble,-2,-2)
    resetZoom.setOnClickListener { viewport.reset();preview.changed() }
    val controls=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
    val scroll=ScrollView(this).apply{
        addView(controls,-1,-2)
        isVerticalScrollBarEnabled=true
    }
    root.addView(ScanBody(this,overlay,scroll),LinearLayout.LayoutParams(-1,0,1f))
    val lineButton=pill("Строка"){
        if(end<0)Toast.makeText(this,"Сначала коснись слова",Toast.LENGTH_SHORT).show()
        else {
            val line=words[end].line
            start=words.indexOfFirst { it.line==line }
            end=words.indexOfLast { it.line==line }
            field.setText(lines[line])
            preview.invalidate()
        }
    }
    val allButton=pill("Весь текст"){
        start=0;end=words.lastIndex;field.setText(fullText);preview.invalidate()
    }
    val modes=ScanButtons(this,lineButton,allButton)
    field.setCompoundDrawablesWithIntrinsicBounds(null,null,getDrawable(android.R.drawable.ic_menu_edit)?.mutate()?.apply { setTint(mint) },null)
    controls.addView(field,-1,-2)
    fun submit(kind:String){
        val value=field.text.toString().trim()
        if(value.isBlank() || (kind=="word" && value.length>100))
            field.error="Выбери слово или короткую фразу"
        else send(value,kind)
    }
    val actions=ScanButtons(this,pill("+ Слово",true){submit("word")},pill("+ Пример",true){submit("example")})
    controls.addView(Space(this),1,dp(8))
    controls.addView(actions,-1,-2)
    controls.addView(Space(this),1,dp(8))
    controls.addView(modes,-1,-2)
    fun setSize(mode:Int){
        modes.mode=mode;actions.mode=mode;bubble.textSize=when(mode){1->14f;3->18f;else->16f}
        bubble.minimumHeight=dp(when(mode){1->48;3->64;else->56})
        scroll.post { scroll.scrollTo(0,0) }
    }
    setSize(prefs.getInt("buttons",0).coerceIn(0,3))
    sizing.setOnClickListener{
        val labels=arrayOf("Авто","Компактные","Обычные","Крупные")
        AlertDialog.Builder(this,android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Размер кнопок сканера")
            .setSingleChoiceItems(labels,actions.mode){dialog,mode->
                prefs.edit().putInt("buttons",mode).apply()
                setSize(mode)
                dialog.dismiss()
            }.setNegativeButton("Отмена",null).show()
    }
    if(words.isEmpty())field.setText(fullText)
}
