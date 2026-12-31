package com.lexicards.app

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CompletableFuture

object WordLookup {
    private val resume = ConcurrentHashMap<String, Long>()

    private fun get(url: String): String {
        val connection = URL(url).openConnection() as HttpsURLConnection
        val host = connection.url.host
        require(System.currentTimeMillis() >= (resume[host] ?: 0L))
        try {
            connection.connectTimeout = 4500
            connection.readTimeout = 5000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", "LexiCards/0.12 Android")
            val code = connection.responseCode
            if (code == 429 || code == 503 || code == 403) {
                val now = System.currentTimeMillis()
                val defaultWait = if (code == 503) 60000L else 3600000L
                val delay = connection.getHeaderField("Retry-After")?.toLongOrNull()
                    ?.coerceIn(1L, 31536000L)?.times(1000L)
                resume[host] = delay?.let { now + it }
                    ?: connection.getHeaderFieldDate("Retry-After", now + defaultWait)
            }
            require(code == 200)
            return connection.inputStream.bufferedReader().use { reader ->
                val body = StringBuilder()
                val chunk = CharArray(4096)
                while (true) {
                    val count = reader.read(chunk)
                    if (count < 0) break
                    require(body.length + count <= 4000000)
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
        val term = Uri.encode(word.trim().lowercase(java.util.Locale.ENGLISH))
        val backup = CompletableFuture.supplyAsync { secondary(term) }
        val primary = runCatching {
            parseWiki(JSONObject(get("https://freedictionaryapi.com/api/v1/entries/en/$term?translations=true")))
        }.getOrNull()
        val other = runCatching { backup.get() }.getOrNull()
        val senses = JSONArray()
        result.put("senses", senses)
        for (source in listOfNotNull(primary, other)) {
            if (!result.has("ipa") && source.has("ipa")) result.put("ipa", source.getString("ipa"))
            val rows = source.optJSONArray("senses") ?: continue
            for (i in 0 until rows.length()) senses.put(rows.getJSONObject(i))
        }
        if (senses.length() == 0 || (0 until senses.length()).none { senses.getJSONObject(it).has("meaning") })
            translate(word)?.let { result.put("translation", it) }
        return result
    }

    private fun secondary(term: String): JSONObject {
        val result = JSONObject()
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
    private fun JSONArray?.objects() = sequence {
        val array = this@objects ?: return@sequence
        for (i in 0 until array.length()) array.optJSONObject(i)?.let { yield(it) }
    }

    internal fun parseWiki(root: JSONObject): JSONObject {
        val result = JSONObject()
        val rows = JSONArray()
        result.put("senses", rows)
        val skip = setOf("archaic", "obsolete", "dated", "rare", "historical", "nonstandard")
        fun collect(items: JSONArray?, part: String, depth: Int) {
            if (depth > 4) return
            for (sense in items.objects()) {
                if (rows.length() >= 160) return
                val tags = sense.optJSONArray("tags") ?: JSONArray()
                if ((0 until tags.length()).any { tags.optString(it) in skip }) continue
                val definition = sense.optString("definition").trim()
                val ru = sense.optJSONArray("translations").objects()
                    .filter { it.optJSONObject("language")?.optString("code") in listOf("ru","rus") }
                    .map { it.optString("word").trim().replace("́", "") }
                    .filter { it.length in 1..70 && it.any { c -> c in 'А'..'я' || c == 'ё' } }
                    .distinct().take(3).joinToString(", ")
                val examples = sense.optJSONArray("examples") ?: JSONArray()
                val choices = JSONArray()
                for (i in 0 until examples.length()) {
                    val text = examples.optString(i).trim()
                    if (text.length in 6..180) choices.put(text)
                    if (choices.length() == 8) break
                }
                if (definition.isNotEmpty() && definition != "null") {
                    val row = JSONObject().put("source","wiki").put("part",part)
                        .put("definition",definition.take(500)).put("choices",choices)
                    if (ru.isNotBlank()) row.put("meaning",ru)
                    rows.put(row)
                }
                collect(sense.optJSONArray("subsenses"), part, depth+1)
            }
        }
        for (entry in root.optJSONArray("entries").objects()) {
            if (!result.has("ipa")) entry.optJSONArray("pronunciations").objects()
                .firstOrNull { it.optString("type").equals("ipa",true) && it.optString("text").isNotBlank() }
                ?.let { result.put("ipa",it.optString("text").take(120)) }
            collect(entry.optJSONArray("senses"), entry.optString("partOfSpeech").take(40), 0)
        }
        return result
    }
}
