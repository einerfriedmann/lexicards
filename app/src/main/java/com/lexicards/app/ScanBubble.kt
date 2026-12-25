package com.lexicards.app

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.view.*
import android.widget.ImageButton
import kotlin.math.roundToInt

internal fun bubbleOffset(fraction: Float, span: Int, size: Int) =
    (fraction.coerceIn(0f, 1f) * (span - size).coerceAtLeast(0)).roundToInt()

internal class ScanBubble(context: Context, scan: () -> Unit, stop: () -> Unit) {
    private val windows = requireNotNull(context.getSystemService(WindowManager::class.java))
    private val prefs = context.getSharedPreferences("floating_scan", Context.MODE_PRIVATE)
    private val size = (48 * context.resources.displayMetrics.density).roundToInt()
    private val params = WindowManager.LayoutParams(size, size,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT).apply {
        gravity = Gravity.TOP or Gravity.LEFT
    }
    private val button = ImageButton(context)
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var fx = prefs.getFloat("x", .96f)
    private var fy = prefs.getFloat("y", .55f)
    private var downX = 0f
    private var downY = 0f
    private var startX = 0
    private var startY = 0
    private var dragging = false
    private var held = false
    private val hold = Runnable { held = true; button.performLongClick() }

    init {
        button.apply {
            contentDescription = "Сканировать экран. Удерживай, чтобы выключить"
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.rgb(167, 234, 213))
                setStroke(size / 24, Color.rgb(14, 43, 48))
            }
            setImageResource(R.drawable.ic_scan)
            setColorFilter(Color.rgb(14, 43, 48))
            val pad = size / 5
            setPadding(pad, pad, pad, pad)
            setOnClickListener { scan() }
            setOnLongClickListener { stop(); true }
            setOnTouchListener { _, event -> touch(event) }
        }
        place()
        windows.addView(button, params)
    }

    private fun place() {
        val metrics = button.resources.displayMetrics
        params.x = bubbleOffset(fx, metrics.widthPixels, size)
        params.y = bubbleOffset(fy, metrics.heightPixels, size)
    }

    fun rotate() {
        button.removeCallbacks(hold)
        dragging = true
        place()
        windows.updateViewLayout(button, params)
    }

    private fun touch(e: MotionEvent): Boolean {
        val dx = e.rawX - downX
        val dy = e.rawY - downY
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.rawX; downY = e.rawY
                startX = params.x; startY = params.y
                dragging = false; held = false
                button.postDelayed(hold, ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_MOVE -> if (!held && (dragging || dx*dx + dy*dy > slop*slop)) {
                dragging = true
                button.removeCallbacks(hold)
                val m = button.resources.displayMetrics
                fx = ((startX + dx) / (m.widthPixels - size).coerceAtLeast(1)).coerceIn(0f,1f)
                fy = ((startY + dy) / (m.heightPixels - size).coerceAtLeast(1)).coerceIn(0f,1f)
                place()
                windows.updateViewLayout(button, params)
            }
            MotionEvent.ACTION_UP -> {
                button.removeCallbacks(hold)
                if (dragging) prefs.edit().putFloat("x", fx).putFloat("y", fy).apply()
                else if (!held) button.performClick()
            }
            MotionEvent.ACTION_CANCEL -> button.removeCallbacks(hold)
        }
        return true
    }

    fun visible(show: Boolean) { button.alpha = if (show) 1f else 0f }
    fun close() {
        button.removeCallbacks(hold)
        windows.removeViewImmediate(button)
    }
}
