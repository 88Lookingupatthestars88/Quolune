package com.pagefold.reader.voice

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File

/**
 * 音色页上用户自己分的组。
 *
 * @param name 组名。用户自己写的，跟音色名没有关系。
 * @param ids  组里的音色 id，一副音色只待在一个组里。
 */
data class Fold(val name: String = "", val ids: List<String> = emptyList())

/** 音色分组仓。整份存一个 JSON。 */
class Folds(ctx: Context) {

    private val f = File(ctx.filesDir, "voice-folds.json")
    private val gson = Gson()
    private val type = object : TypeToken<List<Fold>>() {}.type

    @Volatile private var mem: List<Fold>? = null

    fun all(): List<Fold> {
        mem?.let { return it }
        val list = runCatching {
            if (!f.exists()) return@runCatching emptyList()
            gson.fromJson<List<Fold>>(f.readText(), type) ?: emptyList()
        }.getOrDefault(emptyList())
            .map { Fold(it.name.orEmpty(), it.ids.orEmpty()) }
            .filter { it.name.isNotBlank() && it.ids.isNotEmpty() }
        mem = list
        return list
    }

    fun save(list: List<Fold>): List<Fold> {
        val clean = list.filter { it.name.isNotBlank() && it.ids.isNotEmpty() }
        mem = clean
        runCatching { f.writeText(gson.toJson(clean)) }
        return clean
    }

    /** 把这几个音色放进一个组。它们原本在别的组里就挪过来。 */
    fun put(name: String, ids: Collection<String>): List<Fold> {
        val key = name.trim()
        if (key.isEmpty() || ids.isEmpty()) return all()
        val out = all().map { Fold(it.name, it.ids.filterNot { id -> id in ids }) }
            .filter { it.ids.isNotEmpty() }
            .toMutableList()
        val at = out.indexOfFirst { it.name == key }
        if (at >= 0) out[at] = out[at].copy(ids = (out[at].ids + ids).distinct())
        else out += Fold(key, ids.distinct())
        save(out)
        return out
    }

    /** 组解散。一副音色都不删，只是不再归在这一组。 */
    fun dissolve(name: String): List<Fold> {
        val out = all().filterNot { it.name == name }
        save(out)
        return out
    }

    /** 音色删掉了，它那一格也跟着去掉。 */
    fun forget(id: String): List<Fold> {
        val out = all().map { Fold(it.name, it.ids.filterNot { x -> x == id }) }
            .filter { it.ids.isNotEmpty() }
        save(out)
        return out
    }
}
