package com.lexicards.app

import android.content.Intent
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ShareTargetTest {
    @Test fun targetControlsDestinationEvenIfSenderSpecifiesAnotherField() {
        for ((target, field) in listOf(ShareWord::class.java to "word", ShareExample::class.java to "example")) {
            val intent = Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, "  hold on  ").putExtra(ShareTarget.EXTRA_FIELD, "other")
            val controller = Robolectric.buildActivity(target, intent).create()
            try {
                val outgoing = shadowOf(controller.get()).nextStartedActivity
                assertEquals(MainActivity::class.java.name, outgoing.component?.className)
                assertEquals(field, outgoing.getStringExtra(ShareTarget.EXTRA_FIELD))
                assertEquals("hold on", outgoing.getStringExtra(Intent.EXTRA_TEXT))
            } finally { controller.destroy() }
        }
    }

    @Test fun invalidSharesAreNeverForwarded() {
        for (text in listOf(" ", "a".repeat(20001))) {
            val intent = Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, text)
            val controller = Robolectric.buildActivity(ShareWord::class.java, intent).create()
            try { assertNull(shadowOf(controller.get()).nextStartedActivity) }
            finally { controller.destroy() }
        }
    }
}
