package tribixbite.cleverkeys.swipe

import tribixbite.cleverkeys.a11y.KeyboardGeometry
import kotlin.math.hypot
import kotlin.math.roundToLong

/**
 * The gap of a split keyboard (`latn_qwerty_us_gboard_split`): a vertical strip, at least a key
 * wide, that no key of any letter row reaches into. View px.
 *
 * The CTC encoder learned from unsplit boards, where neighbouring letters are one key apart. On a
 * split board the two halves are several keys apart, and the finger spends part of the swipe over
 * nothing. So the adapter decodes a split board CLOSED: the key centres and the trace both have
 * the strip cut out ([close], [closeTrace]), which puts the halves side by side again.
 */
internal class SplitGap(val start: Float, val end: Float) {

    val width: Float get() = end - start

    /** [x] on the closed board; anywhere inside the gap is the seam between the halves. */
    fun close(x: Float): Float = when {
        x <= start -> x
        x >= end -> x - width
        else -> start
    }

    /** A trace in view px with one timestamp (ms) per point. */
    class Trace(val x: FloatArray, val y: FloatArray, val t: LongArray)

    /**
     * The trace on the closed board. Where the finger crossed from one half to the other, the
     * samples over the gap are dropped and the time of the crossing shrinks with its length, so
     * the finger keeps its speed; without that it would seem to stop at the seam, on T, G or V.
     * A finger that only strayed into the gap and came back, or started or ended there, keeps its
     * samples, at the seam.
     */
    fun closeTrace(x: FloatArray, y: FloatArray, t: LongArray): Trace {
        val n = x.size
        val outX = FloatArray(n); val outY = FloatArray(n); val outT = LongArray(n)
        var size = 0
        var cut = 0L // ms removed so far
        fun side(i: Int): Int = if (x[i] <= start) -1 else if (x[i] >= end) 1 else 0
        fun add(i: Int) {
            outX[size] = close(x[i]); outY[size] = y[i]; outT[size] = t[i] - cut
            size++
        }
        var last = -1 // the last sample on a half
        var i = 0
        while (i < n) {
            val s = side(i)
            if (s == 0) { i++; continue }
            if (last < 0 || side(last) == s) {
                // Same half (or the first one reached): what lies between stays, at the seam.
                for (j in last + 1 until i) add(j)
            } else {
                val from = last
                var length = 0f
                for (j in from + 1..i) length += hypot(x[j] - x[j - 1], y[j] - y[j - 1])
                val closed = hypot(close(x[i]) - close(x[from]), y[i] - y[from])
                val elapsed = t[i] - t[from]
                val kept = if (length > 0f) (elapsed * (closed / length).coerceAtMost(1f)).roundToLong() else elapsed
                cut += elapsed - kept.coerceIn(minOf(1L, elapsed), elapsed)
            }
            add(i)
            last = i
            i++
        }
        for (j in last + 1 until n) add(j)
        return Trace(outX.copyOf(size), outY.copyOf(size), outT.copyOf(size))
    }

    companion object {
        /**
         * The widest strip between [keys] (every key of the letter rows, any order) that is at
         * least one mean key wide, or null: a board in one piece, as every other layout is.
         */
        fun of(keys: List<KeyboardGeometry.KeyBounds>): SplitGap? {
            if (keys.isEmpty()) return null
            val meanWidth = keys.map { it.right - it.left }.average().toFloat()
            var reach = Float.MAX_VALUE
            var best: SplitGap? = null
            for (key in keys.sortedBy { it.left }) {
                if (reach == Float.MAX_VALUE) reach = key.right
                if (key.left - reach >= meanWidth && key.left - reach > (best?.width ?: 0f)) best = SplitGap(reach, key.left)
                reach = maxOf(reach, key.right)
            }
            return best
        }
    }
}
