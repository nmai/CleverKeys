package tribixbite.cleverkeys.autocorrect

import tribixbite.cleverkeys.a11y.KeyboardGeometry
import tribixbite.cleverkeys.swipe.KeyLetter

/**
 * The letter keys of the keyboard on screen, as centre points in the view's pixels.
 *
 * [unit] is the length every distance is divided by: the narrower side of a typical letter key.
 * One length for both directions, because fingers scatter about equally far sideways and up and
 * down whatever the key's shape (34 px and 33 px on 135 × 206 px keys, eval doc §2), and the
 * narrower side so that landscape's wide, short keys do not make a tap look vaguer than it is.
 *
 * A letter can have several keys (G and V on a split layout); each centre counts.
 */
class LetterKeys(private val centres: Map<Char, List<Pair<Float, Float>>>, private val unit: Float) {

    /** The tap at ([x], [y]) that typed [letter], or null when [letter] has no key of its own here. */
    fun tap(letter: Char, x: Float, y: Float): LetterTap? {
        val own = letter.lowercaseChar()
        if (unit <= 0f || own !in centres) return null
        val distances = HashMap<Char, Float>(centres.size * 2)
        for ((c, points) in centres) {
            distances[c] = points.minOf { (cx, cy) ->
                val dx = (x - cx) / unit
                val dy = (y - cy) / unit
                dx * dx + dy * dy
            }
        }
        return LetterTap(own, distances)
    }

    companion object {
        /** The letter keys among [rects], the view's own hit-test cells ([KeyboardGeometry.computeKeyRects]). */
        fun of(rects: List<KeyboardGeometry.KeyRect>): LetterKeys {
            val centres = LinkedHashMap<Char, MutableList<Pair<Float, Float>>>()
            val widths = ArrayList<Float>()
            val heights = ArrayList<Float>()
            for (rect in rects) {
                val letter = KeyLetter.centreLetterOf(rect.kv) ?: continue
                val b = rect.bounds
                centres.getOrPut(letter) { ArrayList(1) } += ((b.left + b.right) / 2f) to ((b.top + b.bottom) / 2f)
                widths += b.right - b.left
                heights += b.bottom - b.top
            }
            return LetterKeys(centres, if (widths.isEmpty()) 0f else minOf(median(widths), median(heights)))
        }

        private fun median(values: MutableList<Float>): Float {
            values.sort()
            return values[values.size / 2]
        }
    }
}

/**
 * One letter key press: the [letter] it typed and how far the finger landed from every letter key.
 * Holds distances rather than a point, so it stays right when the keyboard is resized, folded or
 * switched to another layout in the middle of a word. Immutable.
 */
class LetterTap internal constructor(val letter: Char, private val distances: Map<Char, Float>) {

    /**
     * How much farther (squared, in [LetterKeys] units) the finger was from [other]'s key than from
     * the key it typed: 0 on the border between the two and 1 in the middle of a square key for the
     * key beside it. Never negative. [Float.NaN] when [other] has no key of its own (`é` on QWERTY).
     */
    fun excess(other: Char): Float {
        val there = distances[other] ?: return Float.NaN
        return (there - distances.getValue(letter)).coerceAtLeast(0f)
    }

    internal fun within(limit: Float): String =
        distances.keys.filter { excess(it) <= limit }.joinToString("")
}

/**
 * The taps that typed a word, one entry per character; null where the position is not known (a
 * letter from a popup, pasted text, a word the caret was moved into). Immutable. Two are equal when
 * they hold the same presses, which is what the autocorrect memo compares.
 */
class WordTaps(taps: List<LetterTap?>) {
    private val taps: List<LetterTap?> = taps.toList()

    val size: Int get() = taps.size

    operator fun get(index: Int): LetterTap? = taps[index]

    /**
     * For each character, the letters its tap came within [limit] ([LetterTap.excess]) of typing:
     * a few at most, so the dictionary sweep can look a letter up in them for every word.
     */
    fun nearMisses(limit: Float): List<String> = taps.map { it?.within(limit) ?: "" }

    /** The taps of the word's first [count] characters. */
    fun take(count: Int): WordTaps = WordTaps(taps.take(count))

    override fun equals(other: Any?): Boolean = other is WordTaps && taps == other.taps
    override fun hashCode(): Int = taps.hashCode()
}
