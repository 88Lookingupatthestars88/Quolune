package com.pagefold.reader.voice

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File

/** 音色改名表。键是音色 id，值是用户起的名字。 */
class Aliases(ctx: Context) {

    private val f = File(ctx.filesDir, "voice-alias.json")
    private val gson = Gson()
    private val type = object : TypeToken<Map<String, String>>() {}.type

    @Volatile private var mem: Map<String, String>? = null

    fun all(): Map<String, String> {
        mem?.let { return it }
        val map = runCatching {
            if (!f.exists()) return@runCatching emptyMap()
            gson.fromJson<Map<String, String>>(f.readText(), type) ?: emptyMap()
        }.getOrDefault(emptyMap())
            .filter { it.key.isNotBlank() && it.value.isNotBlank() }
        mem = map
        return map
    }

    /** 名字清空 = 回到出厂那个。 */
    fun put(id: String, name: String): Map<String, String> {
        val key = id.trim()
        if (key.isEmpty()) return all()
        val next = all().toMutableMap()
        val want = name.trim()
        if (want.isEmpty()) next.remove(key) else next[key] = want
        mem = next
        runCatching { f.writeText(gson.toJson(next)) }
        Catalog.loadAlias(next)
        return next
    }

    fun forget(id: String): Map<String, String> = put(id, "")
}
