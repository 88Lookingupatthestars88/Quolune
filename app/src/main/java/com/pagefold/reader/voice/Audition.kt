package com.pagefold.reader.voice

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** 试听用的播放器，全局一个。谁在响，只有一个地方记着：这里。 */
object Audition {

    private val main = Handler(Looper.getMainLooper())

    private var mp: MediaPlayer? = null

    /** 每次换一段自增。旧回调对不上就直接丢掉。 */
    private var gen = 0

    /** 放到止点就停的那只定时器。 */
    private var endTick: Runnable? = null

    /** 正在响的那一副。null = 没在响。 */
    var playingId: String? by mutableStateOf(null)
        private set

    fun isOn(id: String): Boolean = playingId == id

    fun stop() {
        gen++
        playingId = null
        endTick?.let { main.removeCallbacks(it) }
        endTick = null
        val p = mp
        mp = null
        if (p != null) {
            runCatching { p.stop() }
            runCatching { p.release() }
        }
    }

    /**
     * 播一个本地文件。失败回 false，不抛。
     *
     * @param speed 语速百分数，100 = 原速。合成时烘不进去，全在这一层设。
     * @param pitch 音调百分数，100 = 原调。有的机器上设不动，设不上就当原调。
     * @param frac  从这一成处开始放，0..1
     * @param until 放到这一成处就停，0..1。到点自己收；整条放到底就传 1
     */
    fun play(
        id: String,
        path: String,
        speed: Int = 100,
        pitch: Int = 100,
        frac: Float = 0f,
        until: Float = 1f,
    ): Boolean {
        stop()
        val mine = gen
        val p = MediaPlayer()
        return try {
            p.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            java.io.FileInputStream(path).use { p.setDataSource(it.fd) }
            p.setOnCompletionListener {
                main.post { if (mine == gen) playingId = null }
                runCatching { it.release() }
                if (mp === it) mp = null
            }
            p.setOnErrorListener { bad, _, _ ->
                main.post { if (mine == gen) playingId = null }
                runCatching { bad.release() }
                if (mp === bad) mp = null
                true
            }
            p.prepare()
            /* 从这一条的这一成处开始放。整块音频按段切开显示，段落落在中间时靠它跳。 */
            val total = Wav.ms(java.io.File(path))?.takeIf { it > 0 }
                ?: runCatching { p.duration }.getOrDefault(0).toLong()
            val from = (total * frac.coerceIn(0f, 1f)).toLong()
            val to = (total * until.coerceIn(0f, 1f)).toLong()
            if (total > 0 && from > 0) runCatching { p.seekTo(from.toInt()) }
            /* 原速原调就一个字不碰播放器：设一遍等于让它走一次重采样，白添一层。 */
            if (speed != 100 || pitch != 100) {
                runCatching {
                    val ps = p.playbackParams.setSpeed(speed.coerceIn(50, 300) / 100f)
                    runCatching { ps.setPitch(pitch.coerceIn(50, 200) / 100f) }
                    p.playbackParams = ps
                }
            }
            p.start()
            if (speed != 100) {
                // 有些机型要在 start 之后再设一次才认。
                runCatching { p.playbackParams = p.playbackParams.setSpeed(speed.coerceIn(50, 300) / 100f) }
            }
            mp = p
            playingId = id
            /* 到达止点后停止播放。 */
            if (total > 0 && to > from + 60) {
                val tick = object : Runnable {
                    override fun run() {
                        if (mine != gen) return
                        val at = runCatching { p.currentPosition }.getOrDefault(0).toLong()
                        if (at >= to) { stop(); return }
                        main.postDelayed(this, 50)
                    }
                }
                endTick = tick
                main.postDelayed(tick, 50)
            }
            true
        } catch (_: Throwable) {
            runCatching { p.release() }
            if (mp === p) mp = null
            playingId = null
            false
        }
    }
}
