package com.lexicards.app

import android.content.res.AssetManager
import org.json.JSONObject
import java.util.Locale
import java.util.zip.CRC32

internal object Offline {
    @Volatile private var common: JSONObject? = null

    fun preview(assets:AssetManager,input:String):String? {
        val key=input.trim().lowercase(Locale.ENGLISH)
        val curated=common ?: assets.open("senses.js").bufferedReader().use {
            JSONObject(it.readText().substringAfter("const localMeanings = ").substringBefore("};\nfunction offlineEntry")+"}")
        }.also { common=it }
        val choices=curated.optJSONArray(key)
        if(choices!=null)return choices.getJSONArray(1).getString(0)
        return read(assets,key)?.optJSONArray("meanings")?.optString(0)
    }

    fun read(assets: AssetManager, input:String):JSONObject? {
        val key=input.trim().lowercase(Locale.ENGLISH).replace('’','\'').replace(Regex("\\s+")," ")
        if(key.length !in 1..100)return null
        val forms=linkedSetOf(key)
        if(key.endsWith("ies")) forms.add(key.dropLast(3)+"y")
        if(key.endsWith("s"))forms.add(key.dropLast(1))
        if(key.endsWith("es"))forms.add(key.dropLast(2))
        for(suffix in listOf("ing","ed")) if(key.endsWith(suffix)){
            val stem=key.removeSuffix(suffix)
            forms.add(stem);forms.add(stem+"e")
            if(stem.length>=3 && stem.last()==stem[stem.length-2])forms.add(stem.dropLast(1))
        }
        for(form in forms){
            val index=CRC32().apply { update(form.toByteArray()) }.value%512
            val row=assets.open("lexicon/$index.json").bufferedReader().use {
                JSONObject(it.readText()).optJSONArray(form)
            } ?: continue
            return JSONObject().put("lemma",form).put("meanings",row.getJSONArray(0)).put("pairs",row.getJSONArray(1)).put("links",row.optJSONArray(2)).put("parts",row.optString(3,""))
        }
        return null
    }
}
