package com.pagefold.reader.voice

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File

/** 一个可用的音色。param 的含义随 kind 变化。 */
data class Voice(
    val id: String,
    val name: String,
    val kind: String,          // preset / design / clone / system
    val engine: String,        // mimo / system / 声源 id
    val param: String,
    val desc: String = "",
    val gender: String = "",   // f / m / ""
    val age: String = "",      // young / middle / old
    val tags: List<String> = emptyList(),
    val builtin: Boolean = false,
    /** 用户起的名。空 = 用出厂那个 [name]。 */
    val alias: String = "",
) {
    /** 界面上写出来的名字。引用仍然走 [name]，改名不影响谁在用哪一副。 */
    fun title(): String = alias.ifBlank { name }

    val modelId: String
        get() = when (kind) {
            "design" -> "mimo-v2.5-tts-voicedesign"
            "clone" -> "mimo-v2.5-tts-voiceclone"
            else -> "mimo-v2.5-tts"
        }

    /** 自建音色不读 style 参数，永远一个调；只有预设会随情绪变。 */
    val reactsToStyle: Boolean get() = kind == "preset"
}

/** 音色仓：内置目录 + 用户导入，存成一个 JSON。 */
class VoiceBox(ctx: Context) {
    private val f = File(ctx.filesDir, "voices.json")
    private val gson = Gson()

    /** 内存里缓存的那一份。播放时每一句都要重算音色池，每次都读文件、跑 Gson 就是每句两次磁盘读。 */
    @Volatile private var mem: List<Voice>? = null

    /** 用户自己那几副。同样要兜 null：老 voices.json 里可能没有 desc / gender / age / tags / bu。 */
    fun custom(): List<Voice> {
        mem?.let { return it }
        val list = runCatching {
            if (!f.exists()) return@runCatching emptyList()
            val t = object : TypeToken<List<Voice>>() {}.type
            val raw = gson.fromJson<List<Voice>>(f.readText(), t) ?: emptyList()
            raw.mapNotNull { v ->
                runCatching {
                    v.copy(
                        id = v.id ?: "",
                        name = v.name ?: "",
                        kind = v.kind ?: "preset",
                        engine = v.engine ?: "mimo",
                        param = v.param ?: "",
                        desc = v.desc ?: "",
                        gender = v.gender ?: "",
                        age = v.age ?: "",
                        tags = v.tags ?: emptyList(),
                        alias = v.alias ?: "",
                    )
                }.getOrNull()?.takeIf { it.name.isNotBlank() }
            }
        }.getOrDefault(emptyList())
        mem = list
        return list
    }

    fun save(list: List<Voice>) {
        mem = list
        runCatching { f.writeText(gson.toJson(list)) }
    }

    fun add(v: Voice): List<Voice> {
        val list = custom().toMutableList()
        if (list.none { it.id == v.id }) list.add(v)
        save(list)
        return list
    }

    fun remove(id: String): List<Voice> {
        val list = custom().filterNot { it.id == id }
        save(list)
        return list
    }

    /** 导入一包。认的写法见 [Pack] —— 咱自己做的包、别家软件导出的包、纯数组、包了一层 { voices: [...] }，都能读进来。 */
    fun import(raw: String): Pair<Int, String> {
        val (incoming, note) = Pack.read(raw)
        if (incoming.isEmpty()) return 0 to note

        val cur = custom().toMutableList()
        val builtinNames = Catalog.MIMO.map { it.name + "/" + it.engine }.toSet()
        var n = 0
        var dup = 0
        incoming.forEach { v ->
            val sig = v.name + "/" + v.engine
            val exists = builtinNames.contains(sig) ||
                cur.any { it.name == v.name && it.engine == v.engine }
            if (exists) {
                dup++
            } else {
                cur.add(v); n++
            }
        }
        save(cur)
        return n to when {
            n > 0 && dup > 0 -> "收下 $n 副，另有 $dup 副已经有了"
            n > 0 -> "收下 $n 副"
            else -> note + "，都已经有了"
        }
    }

    /** 只导自建。 */
    fun export(): String = Pack.write(custom())

    /** 连内置一起导 —— 换手机、重装，不必再一个个找回来。 */
    fun exportAll(): String = Pack.write(Catalog.MIMO + custom())

}

/** 内置音色目录。不落盘，每次拼在自定义前面。 */
object Catalog {

    /** 用户改过的名字，键是音色 id。由 [com.pagefold.reader.App.boot] 灌进来。 */
    @Volatile private var aliasMap: Map<String, String> = emptyMap()

    fun loadAlias(next: Map<String, String>) {
        aliasMap = next
    }

    /** 给一副音色套上改过的名字。名字本体不动，引用不断。 */
    fun mask(v: Voice): Voice =
        aliasMap[v.id]?.takeIf { it.isNotBlank() }?.let { v.copy(alias = it) } ?: v

    private fun maskAll(list: List<Voice>): List<Voice> = list.map(::mask)

    /** 这个名字现在显示成什么。改名只动显示，引用仍然是 [Voice.name]。 */
    fun shown(name: String, custom: List<Voice>): String {
        if (name.isBlank()) return name
        val v = all(custom).firstOrNull { it.name == name || it.param == name }
        return v?.title() ?: name
    }

    val MIMO: List<Voice> = listOf(
        Voice("mimo_bingtang", "冰糖", "preset", "mimo", "冰糖", "甜美活泼的少女音", "f", "young", listOf("甜", "少女"), true),
        Voice("mimo_moli", "茉莉", "preset", "mimo", "茉莉", "温柔知性的女声", "f", "middle", listOf("知性", "温柔"), true),
        Voice("mimo_suda", "苏打", "preset", "mimo", "苏打", "阳光有活力的少年音", "m", "young", listOf("少年", "阳光"), true),
        Voice("mimo_baihua", "白桦", "preset", "mimo", "白桦", "沉稳磁性的成熟男声", "m", "middle", listOf("成熟", "磁性"), true),
        Voice("mimo_mia", "Mia", "preset", "mimo", "Mia", "English female", "f", "young", listOf("en"), true),
        Voice("mimo_chloe", "Chloe", "preset", "mimo", "Chloe", "English female", "f", "young", listOf("en"), true),
        Voice("mimo_milo", "Milo", "preset", "mimo", "Milo", "English male", "m", "young", listOf("en"), true),
        Voice("mimo_dean", "Dean", "preset", "mimo", "Dean", "English male", "m", "middle", listOf("en"), true),
    )

    fun all(custom: List<Voice>): List<Voice> = maskAll(MIMO + custom)

    /** 现在真正能用的那些音色，含本机朗读引擎的话音。 */
    fun ours(
        engines: List<com.pagefold.reader.field.EngineCfg>,
        custom: List<Voice>,
    ): List<Voice> {
        val on = engines.filter { it.on }
        if (on.isEmpty()) return emptyList()
        val srcs = on.map { it.src }.toSet()
        val out = ArrayList<Voice>(24)
        if (com.pagefold.reader.field.VoiceSource.SYSTEM in srcs) {
            on.filter { it.protocol == "system" }
                .forEach { e -> out += local(e) }
        }
        if (com.pagefold.reader.field.VoiceSource.MIMO in srcs) {
            out += MIMO.filter { it.engine == "mimo" }
            out += custom.filter { it.engine == "mimo" }
        }
        // 「添一副」建出来的声源：音色名直接写在声源上（OpenAI 的 alloy、硅基的 alex…）。
        on.filter { it.protocol in com.pagefold.reader.field.Presets.WITH_VOICES }.forEach { e ->
            e.voiceList().forEach { tok -> out += spoken(e, tok) }
            out += custom.filter { it.engine == e.id }
        }
        if (com.pagefold.reader.field.VoiceSource.OPENAI in srcs) {
            out += custom.filter { it.engine != "mimo" && it.engine != "system" }
        }
        return maskAll(out)
    }

    /** 按音色分组，给界面用。念不出声的不出现。 */
    fun groups(
        engines: List<com.pagefold.reader.field.EngineCfg>,
        custom: List<Voice>,
    ): List<Pair<String, List<Voice>>> {
        /* 模型空着的一副不列音色。判据只留一处，见 [Engines.voicable]。 */
        val on = engines.filter {
            it.on && com.pagefold.reader.field.Engines.voicable(it)
        }
        if (on.isEmpty()) return emptyList()
        return on.map { e ->
            val mine = when (e.src) {
                com.pagefold.reader.field.VoiceSource.MIMO ->
                    MIMO.filter { it.engine == "mimo" } + custom.filter { it.engine == "mimo" }
                com.pagefold.reader.field.VoiceSource.SYSTEM -> local(e)
                com.pagefold.reader.field.VoiceSource.OPENAI ->
                    custom.filter { it.engine != "mimo" && it.engine != "system" }
            }
            // 标准口的声源自己带着音色名，一并列出来；它底下自造的音色也挂这里。
            val mine2 = if (e.protocol in com.pagefold.reader.field.Presets.WITH_VOICES) {
                e.voiceList().map { spoken(e, it) } + custom.filter { it.engine == e.id }
            } else mine
            e.name to maskAll(mine2)
        }.filter { it.second.isNotEmpty() }
    }

    /**
     * 本机声源底下配的那一副话音，挂在这条声源的 id 上。
     *
     * 话音表是按包名缓存的（[SysCache]），这里把它认到具体那一条上。
     */
    private fun local(e: com.pagefold.reader.field.EngineCfg): List<Voice> {
        val all = SysCache.of(e.base)
        val want = (e.voices ?: "").trim()
        if (want.isBlank()) return all
        val hit = all.firstOrNull { it.param == want }
        /* 话音表还没读到的那一会儿也列出来：param 里已经写着包名和话音名，念不需要那张表。 */
            ?: return listOf(
                Voice(
                    id = e.id,
                    name = e.name,
                    kind = "system",
                    engine = e.id,
                    param = want,
                )
            )
        return listOf(hit.copy(id = e.id, engine = e.id))
    }

    /** 一副「标准口」音色：名字就是一个词，直接当 voice 发出去。 */
    private fun spoken(e: com.pagefold.reader.field.EngineCfg, token: String): Voice {
        // 名字里的模型前缀跟着 [EngineCfg.modelOr] 走。
        val t = com.pagefold.reader.field.Presets.spokenToken(e.modelOr(), token)
        return Voice(
            id = "s_" + e.id + "_" + t,
            name = label(t),
            kind = "spoken",
            engine = e.id,
            param = t,
            /* 描述留空。这一行的第二排已经有「家里名字 + 描述」两块，这里再写一遍家名，屏幕上就是「硅基流动 硅基流动」。 */
            desc = "",
            builtin = true,
        )
    }

    /** 音色名太长，界面上得给它一个能读的写法。 */
    private fun label(token: String): String {
        val t = token.trim()
        val bare = if (t.contains(':')) t.substringAfterLast(':').trim() else t
        val nice = NICE[bare.lowercase()] ?: return bare
        return "$nice $bare"
    }

    /** 官方音色表上写着的中文名。只有查得到的才写，查不到的显示原名。 */
    private val NICE = mapOf(
        /* DeepSeek 官方给的那两个名字。 */
        "stella" to "海星",
        "tide" to "暗潮",
        "alex" to "沉稳男声",
        "benjamin" to "低沉男声",
        "charles" to "磁性男声",
        "david" to "欢快男声",
        "anna" to "沉稳女声",
        "bella" to "激情女声",
        "claire" to "温柔女声",
        "diana" to "欢快女声",
    )

    fun byName(list: List<Voice>, name: String): Voice? =
        list.firstOrNull { it.name == name } ?: list.firstOrNull { it.param == name } ?: list.firstOrNull { it.id == name }
}
