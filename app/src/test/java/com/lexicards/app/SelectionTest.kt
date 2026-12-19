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
class SelectionTest {
    @Test fun selectedTextUsesExistingSharePath() {
        val intent = Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain")
            .putExtra(Intent.EXTRA_PROCESS_TEXT, "  hold on  ")
        val controller = Robolectric.buildActivity(ImportActivity::class.java, intent).create()
        try {
            val outgoing = shadowOf(controller.get()).nextStartedActivity
            assertEquals(MainActivity::class.java.name, outgoing.component?.className)
            assertEquals("hold on", SharedTextIntake.parse(outgoing.action, outgoing.type,
                outgoing.getStringExtra(Intent.EXTRA_TEXT), null))
        } finally { controller.destroy() }
    }

    @Test fun emptyOrOversizedSelectionIsNeverForwarded() {
        for (text in listOf(" ", "a".repeat(20001))) {
            val intent = Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain")
                .putExtra(Intent.EXTRA_PROCESS_TEXT, text)
            val controller = Robolectric.buildActivity(ImportActivity::class.java, intent).create()
            try { assertNull(shadowOf(controller.get()).nextStartedActivity) }
            finally { controller.destroy() }
        }
    }
}
