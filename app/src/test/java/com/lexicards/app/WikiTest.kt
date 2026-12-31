package com.lexicards.app

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WikiTest {
    @Test fun preserveSenseBoundaries() {
        val raw = JSONObject("""{"entries":[{"partOfSpeech":"verb","pronunciations":[{"type":"IPA","text":"/test/"}],
        "senses":[{"definition":"old","tags":["obsolete"]},
        {"definition":"to test","translations":[{"language":{"code":"de"},"word":"prüfen"},
        {"language":{"code":"ru"},"word":"проверять"}],"examples":["Test the brakes.","We should test the new brakes."],
        "subsenses":[{"definition":"to challenge","examples":["It will test your patience."]}]}]}]}""")
        val data = WordLookup.parseWiki(raw)
        assertEquals("/test/",data.getString("ipa"))
        val rows = data.getJSONArray("senses")
        assertEquals(2,rows.length())
        assertEquals("проверять",rows.getJSONObject(0).getString("meaning"))
        assertEquals(2,rows.getJSONObject(0).getJSONArray("choices").length())
        assertFalse(rows.getJSONObject(1).has("meaning"))
        assertEquals("It will test your patience.",rows.getJSONObject(1).getJSONArray("choices").getString(0))
    }
}
