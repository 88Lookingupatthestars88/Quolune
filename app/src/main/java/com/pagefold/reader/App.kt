package com.pagefold.reader

import android.app.Application
import kotlinx.coroutines.launch
import java.io.File
import com.pagefold.reader.book.Shelf
import com.pagefold.reader.field.Field
import com.pagefold.reader.voice.Synth
import com.pagefold.reader.voice.SysVoice
import com.pagefold.reader.voice.VoiceBox

/** 应用级单例容器。所有长生命周期对象挂在这里：设置、书库、音色库、合成器、系统语音。 */
class App : Application() {

    lateinit var field: Field
        private set
    lateinit var shelf: Shelf
        private set
    lateinit var box: VoiceBox
        private set
    /** 音色页上用户自己分的组。 */
    lateinit var folds: com.pagefold.reader.voice.Folds
        private set
    /** 音色改名表。键是音色 id。 */
    lateinit var aliases: com.pagefold.reader.voice.Aliases
        private set
    /** 每副音色自己那份调法。没调过的音色不在这张表里，跟着全局走。 */
    lateinit var vtune: com.pagefold.reader.field.VoiceTune
        private set
    lateinit var sys: SysVoice
        private set
    lateinit var synth: Synth
        private set

    /** 应用级的长活。离开页面也要跑完的活挂这儿。 */
    val work = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO
    )

    /**
     * 建好了没有。八样全在才算好，[boot] 建到一半抛异常时，前面几样已经赋过值。
     * 同意之前一直是 false，界面上不能碰 [shelf]。
     */
    val ready: Boolean
        get() = ::field.isInitialized && ::shelf.isInitialized && ::box.isInitialized &&
            ::folds.isInitialized && ::aliases.isInitialized && ::vtune.isInitialized &&
            ::sys.isInitialized && ::synth.isInitialized

    private val bootLock = Any()

    /**
     * 把该建的建起来。[Main] 与 [ui.ConsentScreen] 从主线程调，
     * 被别的应用绑起来念字的 [play.TtsEngine] 从合成线程调。
     *
     * @return 建好了没有。建不出来时调用方不许碰下面那几个对象。
     */
    fun ensure(): Boolean {
        if (ready) return true
        synchronized(bootLock) {
            if (ready) return true
            return runCatching {
                boot()
                true
            }.getOrDefault(false)
        }
    }

    /** 同意之后才能建的东西。调用方走 [ensure]，别直接调它。 */
    private fun boot() {
        shelf = Shelf(this)
        box = VoiceBox(this)
        folds = com.pagefold.reader.voice.Folds(this)
        aliases = com.pagefold.reader.voice.Aliases(this)
        com.pagefold.reader.voice.Catalog.loadAlias(aliases.all())
        vtune = com.pagefold.reader.field.VoiceTune(this)
        sys = SysVoice(this)
        synth = Synth(this, sys)
        // 每副音色自己那份调法，合成层要用它改语速、音调、音量。
        synth.tunes = vtune
        // 签子（谁在说话）的账落盘：大书重进时不用把规则整本再跑一遍。
        com.pagefold.reader.book.Marks.attach(filesDir)
        synth.sync(field.now)
        /* 念过的段落按设定的天数清。0 = 一直留。 */
        work.launch { runCatching { synth.sweepKeep(field.now.audioKeep) } }
        // 给「验过的结论」一个落盘的地方，不接就只在内存里记。
        com.pagefold.reader.voice.Speak.attach(this)
        // 本机朗读引擎的话音表：落盘一份，冷启动先把开着的那几台排上。
        com.pagefold.reader.voice.SysCache.attach(this, sys, work)
        com.pagefold.reader.voice.SysCache.warm(field.now.engines)
        /* 库房那几个数：上次的数先摆上，第一帧别画成空的。一个小文件，读在主线程。 */
        runCatching { com.pagefold.reader.field.Vault.load(this) }
        /* 旧书补版式快照。挪到后台线程：这一步要读 shelf.json、给每本书拼一份 JSON。 */
        work.launch {
            runCatching {
                val now = field.now
                val list = shelf.all()
                var dirty = false
                val out = list.map { b ->
                    val j = b.tuneJson ?: ""
                    if (com.pagefold.reader.field.Tune.has(j, "fontSize") && com.pagefold.reader.field.Tune.has(j, "turn")) b
                    else {
                        dirty = true
                        b.copy(tuneJson = com.pagefold.reader.field.Tune.snapshot(now, j))
                    }
                }
                if (dirty) shelf.save(out)
            }
            // 冷启动先把「继续听」摆上：上一次是正常退出的话，shelf 里那一格就是最新的位置。
            runCatching { com.pagefold.reader.play.Shortcuts.refresh(this@App, force = true) }
        }
    }

    override fun onCreate() {
        super.onCreate()
        installCrashLog()
        com.pagefold.reader.ui.Legal.attach(this)
        field = Field(this)
    }

    /** 异常栈写到 files/last-crash.txt。 */
    private fun installCrashLog() {
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            /* 取消不是崩溃：协程 cancel 抛 CancellationException，不记崩溃、不杀进程。 */
            if (e is kotlinx.coroutines.CancellationException) {
                return@setDefaultUncaughtExceptionHandler
            }
            val dump = buildString {
                append(java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US)
                    .format(java.util.Date()))
                append('\n').append(t?.name).append('\n')
                append(android.util.Log.getStackTraceString(e))
            }
            /* 只写应用私有目录。外置那份在 Android 10 上别的应用读得到，不写。 */
            runCatching { File(filesDir, "last-crash.txt").writeText(dump) }
            prev?.uncaughtException(t, e)
        }
    }

    override fun onTerminate() {
        runCatching { if (::sys.isInitialized) sys.shutdown() }
        super.onTerminate()
    }
}
