package com.lexicards.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

/** Accept a text selection from the system Sharesheet, never forward URI grants or arbitrary extras. */
abstract class ShareTarget : Activity() {
    abstract val field: String

    final override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        try {
            if (state != null || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
            val text = SharedTextIntake.parse(intent.action, intent.type,
                intent.getCharSequenceExtra(Intent.EXTRA_TEXT),
                intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text)
            if (text == null) {
                Toast.makeText(this, "Выдели текст и нажми «Поделиться».", Toast.LENGTH_SHORT).show()
                return
            }
            startActivity(Intent(this, MainActivity::class.java).apply {
                action = Intent.ACTION_SEND
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
                putExtra(EXTRA_FIELD, field)
            })
        } catch (_: IllegalArgumentException) {
            Toast.makeText(this, "Выдели до 20 000 символов.", Toast.LENGTH_LONG).show()
        } finally {
            finish()
        }
    }

    companion object {
        const val EXTRA_FIELD = "com.lexicards.app.SHARE_FIELD"
    }
}

class ShareWord : ShareTarget() { override val field = "word" }
class ShareExample : ShareTarget() { override val field = "example" }
