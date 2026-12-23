package tribixbite.cleverkeys.swipe

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import org.junit.Test
import tribixbite.cleverkeys.a11y.KeyboardGeometry
import tribixbite.cleverkeys.swipe.ctc.CtcAzProjection

/** [SplitGap] and what [CtcMappedLayoutBuilder] makes of a split board. */
class SplitGapTest {

    private val gap = SplitGap(500f, 800f)

    private fun rects(file: File) = KeyboardGeometry.computeKeyRects(
        LayoutXmlRows.parse(file), KeyboardGeometry.Params(keyWidth = 100f, rowHeight = 160f, marginTop = 0f, marginLeft = 0f),
    )

    /** The gap of the letter rows, as `CtcMappedLayoutBuilder` looks for it, whatever the script. */
    private fun letterGap(file: File): SplitGap? {
        val all = rects(file)
        val rows = all.filter { KeyLetter.centreLetterOf(it.kv) != null }.map { it.bounds.top }.toSet()
        return SplitGap.of(all.map { it.bounds }.filter { it.top in rows })
    }

    @Test
    fun aSymbolKeyBetweenTheHalvesIsNoGap() {
        fun key(left: Float, right: Float) = KeyboardGeometry.KeyBounds(left, 0f, right, 100f)
        assertThat(SplitGap.of(listOf(key(0f, 100f), key(400f, 500f)))?.width).isEqualTo(300f)
        assertThat(SplitGap.of(listOf(key(0f, 100f), key(400f, 500f), key(150f, 350f)))).isNull()
        assertThat(SplitGap.of(listOf(key(0f, 100f), key(150f, 250f)))).isNull()
        assertThat(SplitGap.of(emptyList())).isNull()
    }

    @Test
    fun onlyTheSplitLayoutHasAGap() {
        val files = File("src/main/layouts").listFiles { f -> f.name.endsWith(".xml") }!!.sorted()
        assertThat(files.size).isGreaterThan(80)
        val split = files.filter { letterGap(it) != null }.map { it.name }
        // Its symbol page and number pad with a π: split too, but never swiped on (no a–z).
        val splitPanes = setOf("symbols_gboard_split_1.xml", "symbols_gboard_split_2.xml", "symbols_gboard_split_numbers.xml")
        assertWithMessage("a layout seen as split has its swipes decoded with a strip cut out")
            .that(split.filterNot { it in splitPanes }).containsExactly("latn_qwerty_us_gboard_split.xml")
        val found = letterGap(File("src/main/layouts/latn_qwerty_us_gboard_split.xml"))!!
        assertThat(found.start).isWithin(0.01f).of(540f)
        assertThat(found.end).isWithin(0.01f).of(802.5f)
    }

    @Test
    fun theClosedSplitBoardIsAQwertyWithBothGsAndBothVs() {
        val built = CtcMappedLayoutBuilder.build(
            rects(File("src/main/layouts/latn_qwerty_us_gboard_split.xml")), CharArray(26) { 'a' + it }, CtcAzProjection::project,
        )!!
        val l = built.layout
        fun x(c: Char) = l.keyCentersX[c - 'a']
        // The top row is ten equal keys again.
        "qwertyuiop".forEachIndexed { i, c -> assertWithMessage("$c").that(x(c)).isWithin(1e-3f).of(0.05f + 0.1f * i) }
        assertThat(l.aliasTargets.map { 'a' + it }).containsExactly('g', 'v').inOrder()
        // The second G and V lie one of their own keys right of the first, across the seam.
        for (i in 0..1) assertThat(l.aliasCentersX[i] - x("gv"[i])).isWithin(1e-3f).of(0.09375f)
        assertThat(l.aliasSecondTargets).isEmpty()
        assertThat(built.letterRowCount).isEqualTo(3)
        assertThat(built.gap).isNotNull()
    }

    @Test
    fun aCrossingLosesTheGapAndKeepsTheFingersSpeed() {
        // 1 px per ms, straight across: 450 → 850 in 400 ms, a sample every 50.
        val x = FloatArray(9) { 450f + 50f * it }
        val out = gap.closeTrace(x, FloatArray(9) { 100f }, LongArray(9) { 1000L + 50L * it })
        // 450, 500 on the left half, then 800, 850 on the right one, 300 px and 300 ms nearer.
        assertThat(out.x.toList()).containsExactly(450f, 500f, 500f, 550f).inOrder()
        assertThat(out.t.toList()).containsExactly(1000L, 1050L, 1051L, 1101L).inOrder()
        assertThat(out.y.toList()).containsExactly(100f, 100f, 100f, 100f)
    }

    @Test
    fun aCrossingBackIsCutToo() {
        val out = gap.closeTrace(floatArrayOf(900f, 850f, 650f, 450f, 400f), FloatArray(5), longArrayOf(0, 50, 250, 450, 500))
        assertThat(out.x.toList()).containsExactly(600f, 550f, 450f, 400f).inOrder()
        // The crossing was 400 px in 400 ms; 100 px of it are left.
        assertThat(out.t.toList()).containsExactly(0L, 50L, 150L, 200L).inOrder()
    }

    @Test
    fun aFingerThatStraysIntoTheGapStaysAtTheSeamWithItsTime() {
        // Past T and back, and a swipe that starts and ends over the gap: nothing is dropped.
        val back = gap.closeTrace(floatArrayOf(480f, 530f, 490f), FloatArray(3), longArrayOf(0, 20, 40))
        assertThat(back.x.toList()).containsExactly(480f, 500f, 490f).inOrder()
        assertThat(back.t.toList()).containsExactly(0L, 20L, 40L).inOrder()
        val ends = gap.closeTrace(floatArrayOf(700f, 820f, 790f), FloatArray(3), longArrayOf(0, 20, 40))
        assertThat(ends.x.toList()).containsExactly(500f, 520f, 500f).inOrder()
        val inside = gap.closeTrace(floatArrayOf(600f, 610f), FloatArray(2), longArrayOf(0, 20))
        assertThat(inside.x.toList()).containsExactly(500f, 500f)
    }
}
