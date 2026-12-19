package com.lexicards.app

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection

object WordLookup {
    private fun get(url: String): String {
        val connection = URL(url).openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = 4500
            connection.readTimeout = 5000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", "LexiCards/0.9 Android")
            require(connection.responseCode == 200)
            return connection.inputStream.bufferedReader().use { reader ->
                val body = StringBuilder()
                val chunk = CharArray(4096)
                while (true) {
                    val count = reader.read(chunk)
                    if (count < 0) break
                    require(body.length + count <= 256000)
                    body.append(chunk, 0, count)
                }
                body.toString()
            }
        } finally { connection.disconnect() }
    }

    fun translate(value: String): String? {
        val phrase = value.trim().replace(Regex("\\s+"), " ")
        if (phrase.isEmpty() || phrase.toByteArray().size > 500) return null
        return runCatching {
            val response = JSONObject(get("https://api.mymemory.translated.net/get?langpair=en%7Cru&q=" + Uri.encode(phrase)))
            if (response.optInt("responseStatus") != 200 || response.optBoolean("quotaFinished")) null
            else response.getJSONObject("responseData").getString("translatedText").trim()
                .takeIf { it.isNotBlank() && !it.startsWith("MYMEMORY WARNING", true) }
        }.getOrNull()
    }

    fun search(word: String): JSONObject {
        val result = JSONObject()
        if (word.isBlank() || word.length > 100 || word.any { it.isISOControl() }) return result
        val term = Uri.encode(word)
        translate(word)?.let { result.put("translation", it) }
        runCatching {
            val entries = JSONArray(get("https://api.dictionaryapi.dev/api/v2/entries/en/" + term))
            val senses = JSONArray()
            result.put("senses", senses)
            for (i in 0 until entries.length()) {
                val entry = entries.getJSONObject(i)
                val phonetics = entry.optJSONArray("phonetics") ?: JSONArray()
                val ipa = entry.optString("phonetic").ifBlank {
                    (0 until phonetics.length()).map { phonetics.getJSONObject(it).optString("text") }
                        .firstOrNull { it.isNotBlank() }.orEmpty()
                }
                if (!result.has("ipa") && ipa.isNotBlank()) result.put("ipa", ipa.take(120))
                val meanings = entry.getJSONArray("meanings")
                for (j in 0 until meanings.length()) {
                    val meaning = meanings.getJSONObject(j)
                    val definitions = meaning.getJSONArray("definitions")
                    for (k in 0 until definitions.length()) {
                        val item = definitions.getJSONObject(k)
                        senses.put(JSONObject().put("part", meaning.optString("partOfSpeech").take(40))
                            .put("definition", item.getString("definition").take(500))
                            .put("example", item.optString("example").take(500)))
                        if (senses.length() >= 48) return result
                    }
                }
            }
        }
        return result
    }
}
