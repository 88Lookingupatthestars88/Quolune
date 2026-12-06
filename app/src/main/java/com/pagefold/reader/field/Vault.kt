package com.pagefold.reader.field

import android.content.Context
import com.google.gson.Gson
import java.io.File

/**
 * 库房那几行的账。定音页切走时整棵组合销毁，切回来先拿这一份当数，扫完再覆盖。
 * [known] = 数出来过没有，没数过就不该把 0 摆出去。
 */
object Vault {
    @Volatile var known = false

    @Volatile var audioBytes = 0L
    @Volatile var audioCount = 0
    @Volatile var bookBytes = 0L
    @Volatile var bookCount = 0
    @Volatile var voiceBytes = 0L
    @Volatile var voiceCount = 0
    @Volatile var bgBytes = 0L
    @Volatile var bgCount = 0
    @Volatile var coverBytes = 0L
    @Volatile var coverCount = 0
    @Volatile var trialCount = 0
    @Volatile var chapterBytes = 0L
    @Volatile var chapterCount = 0

    private val gson = Gson()

    /** 读上一次存下的数。文件没有或读坏了就当没数过。 */
    fun load(ctx: Context) {
        runCatching {
            val f = File(ctx.filesDir, "vault.json")
            if (!f.exists()) return@runCatching
            val all = gson.fromJson(f.readText(), Map::class.java) as? Map<*, *> ?: return@runCatching
            fun n(k: String): Long = (all[k] as? Number)?.toLong() ?: 0L
            audioBytes = n("audioBytes"); audioCount = n("audioCount").toInt()
            bookBytes = n("bookBytes"); bookCount = n("bookCount").toInt()
            voiceBytes = n("voiceBytes"); voiceCount = n("voiceCount").toInt()
            bgBytes = n("bgBytes"); bgCount = n("bgCount").toInt()
            coverBytes = n("coverBytes"); coverCount = n("coverCount").toInt()
            trialCount = n("trialCount").toInt()
            chapterBytes = n("chapterBytes"); chapterCount = n("chapterCount").toInt()
            known = true
        }
    }

    /** 数完一遍存一份，下次冷启动直接上屏。 */
    fun save(ctx: Context) {
        runCatching {
            val all = linkedMapOf(
                "audioBytes" to audioBytes, "audioCount" to audioCount,
                "bookBytes" to bookBytes, "bookCount" to bookCount,
                "voiceBytes" to voiceBytes, "voiceCount" to voiceCount,
                "bgBytes" to bgBytes, "bgCount" to bgCount,
                "coverBytes" to coverBytes, "coverCount" to coverCount,
                "trialCount" to trialCount,
                "chapterBytes" to chapterBytes, "chapterCount" to chapterCount,
            )
            File(ctx.filesDir, "vault.json").writeText(gson.toJson(all))
        }
    }
}
