package com.lexicards.app

import android.app.*
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.Looper
import kotlin.math.roundToInt

/** A single user-approved frame. No files, recording loop or background OCR. */
class FrameService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var owner = ScanActivity.waiting
    private var done = false
    override fun onBind(intent: Intent?) = null

    @Suppress("DEPRECATION")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            val channel = "screen_ocr"
            getSystemService(NotificationManager::class.java)!!.createNotificationChannel(
                NotificationChannel(channel, "Скан экрана", NotificationManager.IMPORTANCE_LOW))
            startForeground(29, Notification.Builder(this, channel).setSmallIcon(R.drawable.ic_scan)
                .setContentTitle("LexiCards · один снимок экрана").build())
            val data = requireNotNull(intent?.getParcelableExtra<Intent>("consent"))
            val session = requireNotNull(getSystemService(MediaProjectionManager::class.java)!!
                .getMediaProjection(Activity.RESULT_OK, data))
            projection = session
            session.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() = complete(null)
            }, handler)
            handler.postDelayed({ complete(null) }, 8000)
            // Wait for the consent and quick settings panels to close.
            handler.postDelayed({ if (!done) runCatching { capture(session) }.onFailure { complete(null) } }, 650)
        } catch (_: Exception) { complete(null) }
        return START_NOT_STICKY
    }

    private fun capture(session: MediaProjection) {
        val metrics = resources.displayMetrics
        val factor = minOf(1f, 2560f / maxOf(metrics.widthPixels, metrics.heightPixels))
        val width = (metrics.widthPixels * factor).roundToInt()
        val height = (metrics.heightPixels * factor).roundToInt()
        val images = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        reader = images
        images.setOnImageAvailableListener({ source ->
            if (!done) {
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
                complete(frame)
            }
        }, handler)
        display = session.createVirtualDisplay("LexiCards", width, height, metrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, images.surface, null, handler)
    }

    private fun complete(bitmap: Bitmap?) {
        if (done) return
        release()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        if (owner === ScanActivity.waiting) owner?.get()?.frame(bitmap)
    }

    private fun release() {
        done = true
        handler.removeCallbacksAndMessages(null)
        display?.release()
        reader?.close()
        projection?.stop()
    }

    override fun onDestroy() {
        if (!done) release()
        super.onDestroy()
    }
}
