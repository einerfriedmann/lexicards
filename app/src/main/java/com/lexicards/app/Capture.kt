package com.lexicards.app

import android.app.*
import android.appwidget.*
import android.content.*
import android.graphics.*
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.*
import android.service.quicksettings.TileService
import android.view.WindowManager
import android.widget.*
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.lang.ref.WeakReference

private fun launch(context: Context, pick: Boolean = false) =
    Intent(context, ScanActivity::class.java).putExtra("pick", pick)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)

private fun shortcut(context: Context, pick: Boolean) = PendingIntent.getActivity(
    context, if (pick) 2 else 1, launch(context, pick),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
)

class CaptureWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val widget = RemoteViews(context.packageName, R.layout.capture_widget)
        widget.setOnClickPendingIntent(R.id.scan, shortcut(context, false))
        widget.setOnClickPendingIntent(R.id.pick, shortcut(context, true))
        manager.updateAppWidget(ids, widget)
    }
}

class ScanTile : TileService() {
    override fun onClick() {
        if (isLocked) return
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(shortcut(this, false))
        else launchLegacy()
    }

    // The PendingIntent overload exists only on API 34+. API 26–33 require Intent.
    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    @Suppress("DEPRECATION")
    private fun launchLegacy() {
        check(Build.VERSION.SDK_INT < 34)
        startActivityAndCollapse(launch(this))
    }
}

open class ImportActivity : Activity() {
    @Suppress("DEPRECATION")
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        if (this is ScanActivity) return
        when (intent.action) {
            Intent.ACTION_PROCESS_TEXT -> deliver(intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString().orEmpty())
            Intent.ACTION_SEND -> loadImage(intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
            else -> finish()
        }
    }

    protected fun fail(reason: String = "Текст не найден. Попробуй скриншот с английским текстом.") {
        Toast.makeText(this, reason, Toast.LENGTH_LONG).show()
        finish()
    }

    protected fun loadImage(uri: Uri?) {
        if (uri == null || uri.scheme != "content") return fail()
        setContentView(ProgressBar(this))
        Thread {
            val bitmap = runCatching {
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true; inSampleSize = 1 }
                contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                require(options.outWidth > 0 && options.outHeight > 0)
                options.inJustDecodeBounds = false
                while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > 3000)
                    options.inSampleSize *= 2
                contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            }.getOrNull()
            runOnUiThread { if (!isDestroyed && !isFinishing) recognize(bitmap) }
        }.start()
    }

    protected fun recognize(bitmap: Bitmap?) {
        if (bitmap == null) return fail()
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContentView(ProgressBar(this))
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        recognizer.process(InputImage.fromBitmap(bitmap, 0))
            .addOnCompleteListener { result ->
                recognizer.close()
                bitmap.recycle()
                if (!isFinishing && !isDestroyed) {
                    if (result.isSuccessful && result.result.text.isNotBlank()) choose(result.result.text)
                    else fail()
                }
            }
    }

    private fun choose(raw: String) {
        val editor = EditText(this).apply {
            setText(raw)
            maxLines = 12
            setSelection(0)
            setTextColor(Color.BLACK)
            setBackgroundColor(Color.WHITE)
        }
        val dialog = AlertDialog.Builder(this, android.R.style.Theme_Material_Light_Dialog_Alert)
            .setTitle("Выдели слово или фразу")
            .setMessage("Можно исправить текст. Без выделения отправится весь текст.")
            .setView(editor)
            .setPositiveButton("В карточку") { _, _ ->
                val a = editor.selectionStart.coerceAtLeast(0)
                val b = editor.selectionEnd.coerceAtLeast(0)
                deliver(if (a == b) editor.text.toString() else editor.text.substring(minOf(a,b), maxOf(a,b)))
            }
            .setNegativeButton("Отмена") { _, _ -> finish() }
            .setOnCancelListener { finish() }.create()
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        dialog.show()
    }

    private fun deliver(value: String) {
        val text = value.trim()
        if (text.isEmpty() || text.length > SharedTextIntake.MAX_TEXT_LENGTH)
            return fail("Выдели от 1 до 20 000 символов.")
        startActivity(Intent(this, MainActivity::class.java).setAction(Intent.ACTION_SEND)
            .setType("text/plain").putExtra(Intent.EXTRA_TEXT, text))
        finish()
    }
}

class ScanActivity : ImportActivity() {
    companion object {
        var waiting: WeakReference<ScanActivity>? = null
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        if (state != null) return finish()
        if (intent.getBooleanExtra("pick", false)) {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*")
                .addCategory(Intent.CATEGORY_OPENABLE), 1)
        } else {
            startActivityForResult(getSystemService(MediaProjectionManager::class.java)!!
                .createScreenCaptureIntent(), 2)
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data == null) return finish()
        if (requestCode == 1) return loadImage(data.data)
        waiting = WeakReference(this)
        try {
            startForegroundService(Intent(this, FrameService::class.java).putExtra("consent", data))
        } catch (_: Exception) { fail("Захват недоступен. Выбери «Из снимка».") }
    }

    fun frame(bitmap: Bitmap?) {
        waiting = null
        if (!isFinishing && !isDestroyed) recognize(bitmap)
    }

    override fun onDestroy() {
        if (waiting?.get() === this) {
            waiting = null
            stopService(Intent(this, FrameService::class.java))
        }
        super.onDestroy()
    }
}
