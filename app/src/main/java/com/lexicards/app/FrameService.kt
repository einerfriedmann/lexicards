package com.lexicards.app

import android.app.*
import android.content.*
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.*
import android.widget.Toast
import kotlin.math.roundToInt

class FrameService : Service() {
    companion object {
        var active = false
            private set
        private var pending: Bitmap? = null
        fun takeFrame() = pending.also { pending = null }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private val owner = ScanActivity.waiting
    private var bubble: ScanBubble? = null
    private var done = false
    private var busy = false
    private val timeout = Runnable { finishFrame(null) }
    private val clearFrame = Runnable { pending = null }
    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) end()
        }
    }
    override fun onBind(intent: Intent?) = null

    @Suppress("DEPRECATION")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || intent.action == "stop") {
            end()
            return START_NOT_STICKY
        }
        if (projection != null || done) return START_NOT_STICKY
        val floating = intent.getBooleanExtra("floating", false)
        try {
            val channel = "screen_ocr"
            getSystemService(NotificationManager::class.java)!!.createNotificationChannel(
                NotificationChannel(channel, "Скан экрана", NotificationManager.IMPORTANCE_LOW))
            val notification = Notification.Builder(this, channel).setSmallIcon(R.drawable.ic_scan)
                .setContentTitle(if (floating) "LexiCards · доступ к экрану" else "LexiCards · один снимок экрана")
            if (floating) {
                val stop = PendingIntent.getService(this, 0, Intent(this, FrameService::class.java)
                    .setAction("stop"), PendingIntent.FLAG_IMMUTABLE)
                notification.setOngoing(true).setContentText("Снимок только по нажатию на кнопку")
                    .addAction(R.drawable.ic_scan, "Выключить", stop)
            }
            startForeground(29, notification.build())
            val data = requireNotNull(intent.getParcelableExtra<Intent>("consent"))
            val session = requireNotNull(getSystemService(MediaProjectionManager::class.java)!!
                .getMediaProjection(Activity.RESULT_OK, data))
            projection = session
            session.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() = end()
            }, handler)
            if (floating) {
                if (Build.VERSION.SDK_INT >= 33)
                    registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF), RECEIVER_NOT_EXPORTED)
                else registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF))
                bubble = ScanBubble(this, ::snap) { end() }
                active = true
            } else snap()
        } catch (_: Exception) {
            if (floating) message("Не удалось включить сканер. Проверь разрешение поверх приложений.")
            end()
        }
        return START_NOT_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        runCatching { bubble?.rotate() }.onFailure { end() }
    }

    private fun snap() {
        if (busy || done || pending != null) return
        busy = true
        bubble?.visible(false)
        handler.postDelayed(timeout, 4000)
        handler.postDelayed({
            if (!done && busy) runCatching { capture() }.onFailure { end() }
        }, if (active) 45L else 650L)
    }

    private fun capture() {
        val metrics = resources.displayMetrics
        val factor = minOf(1f, 2560f / maxOf(metrics.widthPixels, metrics.heightPixels))
        val width = (metrics.widthPixels * factor).roundToInt()
        val height = (metrics.heightPixels * factor).roundToInt()
        val images = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        reader = images
        images.setOnImageAvailableListener({ source ->
            if (!done && source === reader) {
                val frame = runCatching {
                    val image = source.acquireLatestImage() ?: return@setOnImageAvailableListener
                    image.use {
                        val plane = it.planes[0]
                        val padded = Bitmap.createBitmap(plane.rowStride / plane.pixelStride, height, Bitmap.Config.ARGB_8888)
                        padded.copyPixelsFromBuffer(plane.buffer)
                        val cropped = Bitmap.createBitmap(padded, 0, 0, width, height)
                        if (cropped !== padded) padded.recycle()
                        cropped
                    }
                }.getOrNull()
                finishFrame(frame)
            }
        }, handler)
        // Android 14+ allows only one virtual display per consent token.
        val existing = display
        if (existing == null) {
            display = requireNotNull(projection!!.createVirtualDisplay("LexiCards", width, height,
                metrics.densityDpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, images.surface, null, handler))
        } else {
            existing.resize(width, height, metrics.densityDpi)
            existing.surface = images.surface
        }
    }

    private fun finishFrame(bitmap: Bitmap?) {
        if (done || !busy) return
        if (!active) return end(bitmap)
        busy = false
        handler.removeCallbacks(timeout)
        // Disconnect between taps. No recording or on-disk screenshots.
        runCatching { display?.surface = null }.onFailure { return end() }
        reader?.close()
        reader = null
        bubble?.visible(true)
        if (bitmap == null) return message("Кадр недоступен. Возможно, видео защищено.")
        pending = bitmap
        handler.removeCallbacks(clearFrame)
        handler.postDelayed(clearFrame, 5000)
        try {
            startActivity(launchScan(this).setAction("floating.frame"))
        } catch (_: Exception) {
            pending = null
            message("Не удалось открыть снимок поверх приложения.")
        }
    }

    private fun message(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    private fun end(bitmap: Bitmap? = null) {
        if (done) return
        release()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        if (owner === ScanActivity.waiting) owner?.get()?.frame(bitmap)
    }

    private fun release() {
        done = true
        active = false
        pending = null
        handler.removeCallbacksAndMessages(null)
        runCatching { unregisterReceiver(screenOff) }
        runCatching { bubble?.close() }
        bubble = null
        display?.release()
        reader?.close()
        projection?.stop()
    }

    override fun onDestroy() {
        if (!done) release()
        super.onDestroy()
    }
}
