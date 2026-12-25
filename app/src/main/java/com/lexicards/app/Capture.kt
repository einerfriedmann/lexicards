package com.lexicards.app

import android.app.*

import android.content.*
import android.graphics.*
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.service.quicksettings.TileService
import android.view.WindowManager
import android.widget.*
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.lang.ref.WeakReference

internal fun launchScan(context: Context, pick: Boolean = false) =
    Intent(context, ScanActivity::class.java).putExtra("pick", pick)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)

private fun shortcut(context: Context, pick: Boolean) = PendingIntent.getActivity(
    context, if (pick) 2 else 1, launchScan(context, pick),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
)

class ScanTile : TileService() {
    override fun onClick() {
        if (isLocked) return
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(shortcut(this, false))
        else collapseLegacy()
    }

    // The PendingIntent overload does not exist until API 34.
    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    @Suppress("DEPRECATION")
    private fun collapseLegacy() {
        check(Build.VERSION.SDK_INT < 34)
        startActivityAndCollapse(launchScan(this))
    }
}

open class ImportActivity : Activity() {
    internal val scanWorker = java.util.concurrent.Executors.newSingleThreadExecutor()
    private var voice: android.speech.tts.TextToSpeech? = null
    private var ready = false
    private var pendingWord = ""

    internal fun pronounce(word:String) {
        pendingWord=word
        if(voice==null){
            voice=android.speech.tts.TextToSpeech(this) { status ->
                if(isDestroyed || isFinishing)return@TextToSpeech
                val engine=voice ?: return@TextToSpeech
                ready=status==android.speech.tts.TextToSpeech.SUCCESS &&
                    engine.setLanguage(java.util.Locale.UK)>=0
                if(ready && pendingWord.isNotEmpty())pronounce(pendingWord)
                else if(!ready)Toast.makeText(this,"Проверь английский голос в настройках Android.",Toast.LENGTH_SHORT).show()
            }
        }else if(ready)voice?.speak(word,android.speech.tts.TextToSpeech.QUEUE_FLUSH,null,"scan")
    }

    override fun onStop() {
        pendingWord=""
        voice?.stop()
        super.onStop()
    }

    override fun onDestroy() {
        scanWorker.shutdownNow()
        voice?.shutdown()
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        if (this is ScanActivity) return
        when (intent.action) {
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
        scanProgress()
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
        scanProgress()
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        recognizer.process(InputImage.fromBitmap(bitmap, 0))
            .addOnCompleteListener { result ->
                recognizer.close()

                if (!isFinishing && !isDestroyed) {
                    if (result.isSuccessful && result.result.text.isNotBlank()) showScan(bitmap, result.result) { text, field -> deliver(text, field) }
                    else fail("Текст не найден. Приложение может защищать видео от снимков.")
                }
            }
    }

    private fun deliver(value: String, field: String) {
        val text = value.trim()
        if (text.isEmpty() || text.length > SharedTextIntake.MAX_TEXT_LENGTH)
            return fail("Выдели от 1 до 20 000 символов.")
        startActivity(Intent(this, MainActivity::class.java).setAction(Intent.ACTION_SEND)
            .setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).putExtra(ShareTarget.EXTRA_FIELD, field))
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
        when {
            intent.action == "floating.frame" -> recognize(FrameService.takeFrame())
            intent.getBooleanExtra("pick", false) ->
                startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*")
                    .addCategory(Intent.CATEGORY_OPENABLE), 1)
            FrameService.active -> {
                stopService(Intent(this, FrameService::class.java))
                Toast.makeText(this, "Плавающий сканер выключен", Toast.LENGTH_SHORT).show()
                finish()
            }
            else -> AlertDialog.Builder(this)
                .setTitle("Плавающий сканер")
                .setMessage("Разреши показ поверх приложений и доступ к экрану до остановки. Касание — один снимок для распознавания на устройстве. Перетащи кнопку в удобное место. Чтобы выключить, удерживай её или снова нажми плитку.")
                .setPositiveButton("Включить") { _, _ -> enableFloating() }
                .setNeutralButton("Разовый снимок") { _, _ -> consent() }
                .setNegativeButton("Отмена") { _, _ -> finish() }
                .setOnCancelListener { finish() }.show()
        }
    }

    private var floating = false
    private fun enableFloating() {
        floating = true
        if (Settings.canDrawOverlays(this)) return consent()
        try {
            startActivityForResult(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")), 3)
        } catch (_: Exception) { fail("Включи «Поверх других приложений» для LexiCards в настройках.") }
    }

    private fun consent() {
        try {
            startActivityForResult(getSystemService(MediaProjectionManager::class.java)!!
                .createScreenCaptureIntent(), 2)
        } catch (_: Exception) { fail("Захват экрана недоступен.") }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 3) {
            if (Settings.canDrawOverlays(this)) consent() else finish()
            return
        }
        if (resultCode != RESULT_OK || data == null) return finish()
        if (requestCode == 1) return loadImage(data.data)
        if (!floating) waiting = WeakReference(this)
        try {
            startForegroundService(Intent(this, FrameService::class.java).putExtra("consent", data).putExtra("floating", floating))
            if (floating) finish()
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
