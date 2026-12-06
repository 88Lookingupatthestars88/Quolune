package com.pagefold.reader.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue

/**
 * 正文选区。两个端点各记「落在哪一块、块内第几个字」，同时记下那个字在全书的位置。
 *
 * 块内下标只用来画手柄和底色；复制、从这里读、跨页判断都只认全书位置 ——
 * 块滚出屏幕会被回收，那时块内下标就没人认了。
 *
 * @param absOf 块内下标换全书位置。由 [ReadScreen] 接块表，取不到返回 −1。
 */
class Sel(private val absOf: (Long, Int) -> Int) {
    /** 起点落在哪一块。 */
    var dotId by mutableLongStateOf(0L)
        private set

    /** 终点落在哪一块。 */
    var capId by mutableLongStateOf(0L)
        private set

    /** 起点在那一块里的第几个字。−1 = 没选。 */
    var dotLocal by mutableIntStateOf(-1)
        private set

    /** 终点在那一块里的第几个字。−1 = 没选。 */
    var capLocal by mutableIntStateOf(-1)
        private set

    /** 起点那个字在全书的位置。−1 = 没选。 */
    var dotAbs by mutableIntStateOf(-1)
        private set

    /** 终点那个字在全书的位置。−1 = 没选。 */
    var capAbs by mutableIntStateOf(-1)
        private set

    val on: Boolean get() = dotLocal >= 0 && capLocal >= 0 && dotAbs >= 0 && capAbs >= 0

    /** 书里靠前的那一头是不是起点。工具条的横坐标按它取。 */
    val dotFirst: Boolean get() = dotAbs <= capAbs

    /** 选区在书里的起点，尾不含。复制与「从这里读」只认这一处。 */
    val loAbs: Int get() = minOf(dotAbs, capAbs)

    /** 选区在书里的终点，尾不含。 */
    val hiAbs: Int get() = maxOf(dotAbs, capAbs) + 1

    /** 起点定在 [id] 这一块的 [i0]..[i1]。 */
    fun pick(id: Long, i0: Int, i1: Int) {
        if (i0 < 0 || i1 < 0) return
        val a0 = absOf(id, i0)
        val a1 = absOf(id, i1)
        if (a0 < 0 || a1 < 0) return
        dotId = id
        dotLocal = i0
        dotAbs = a0
        capId = id
        capLocal = i1
        capAbs = a1
    }

    /** 起点拖到 [id] 这一块的 [i]。 */
    fun moveDot(id: Long, i: Int) {
        if (i < 0) return
        val a = absOf(id, i)
        if (a < 0) return
        if (capLocal < 0) {
            capId = id
            capLocal = i
            capAbs = a
        }
        dotId = id
        dotLocal = i
        dotAbs = a
    }

    /** 终点拖到 [id] 这一块的 [i]。 */
    fun moveCap(id: Long, i: Int) {
        if (i < 0) return
        val a = absOf(id, i)
        if (a < 0) return
        if (dotLocal < 0) {
            dotId = id
            dotLocal = i
            dotAbs = a
        }
        capId = id
        capLocal = i
        capAbs = a
    }

    /**
     * 终点落到一整页的头一个字。拖动带翻页时用：新页还没画出来，位置由页表给，
     * 等不到 [absOf] 里的那一块。调用方是 [ReadScreen] 的翻页那一路。
     */
    fun moveCapAt(id: Long, i: Int, abs: Int) {
        if (abs < 0) return
        capId = id
        capLocal = i
        capAbs = abs
        if (dotLocal < 0) {
            dotId = id
            dotLocal = i
            dotAbs = abs
        }
    }

    fun clear() {
        dotLocal = -1
        capLocal = -1
        dotAbs = -1
        capAbs = -1
    }
}

/** 手柄拖到屏幕上下边缘时该怎么滚。翻页、滚动两档各接各的。 */
class Edge {
    var push: (Float) -> Unit = {}
}
