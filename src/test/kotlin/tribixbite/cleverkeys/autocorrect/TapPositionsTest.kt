package tribixbite.cleverkeys.autocorrect

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test
import tribixbite.cleverkeys.KeyValue
import tribixbite.cleverkeys.KeyboardData
import tribixbite.cleverkeys.a11y.KeyboardGeometry

/** Where a tap landed, and what that does to the price of a wrong letter ([ChannelEditCost]). */
class TapPositionsTest {

    /** Two rows of 100 × 150 keys: `asd` over `zxc`, with a second D far to the right (split layout). */
    private val rects: List<KeyboardGeometry.KeyRect> = buildList {
        fun key(c: Char, left: Float, top: Float) {
            val kv = KeyValue.makeCharKey(c)
            add(KeyboardGeometry.KeyRect(size, KeyboardData.Key.EMPTY.withKeyValue(0, kv), kv,
                KeyboardGeometry.KeyBounds(left, top, left + 100f, top + 150f)))
        }
        key('a', 0f, 0f); key('s', 100f, 0f); key('d', 200f, 0f); key('d', 700f, 0f)
        key('z', 0f, 150f); key('x', 100f, 150f); key(',', 200f, 150f)
    }
    private val keys = LetterKeys.of(rects)
    private val weights = ChannelWeights()

    /** A tap that typed S, [right] of its centre. The border with D is 50 to the right. */
    private fun s(right: Float) = keys.tap('s', 150f + right, 75f)!!
    private fun taps(vararg taps: LetterTap?) = WordTaps(taps.toList())
    private fun letterCost(a: Char, b: Char) = ChannelEditCost.cost("$a", "$b", weights)

    @Test
    fun excessIsNothingOnTheBorderAndOneInTheMiddleOfTheKey() {
        assertThat(s(50f).excess('d')).isWithin(1e-4f).of(0f)
        assertThat(s(0f).excess('d')).isWithin(1e-4f).of(1f)
        assertThat(s(0f).excess('s')).isEqualTo(0f)
    }

    @Test
    fun distanceIsMeasuredByTheNarrowerSideInBothDirections() {
        // X is 150 below S on keys 100 wide: (150/100)².
        assertThat(s(0f).excess('x')).isWithin(1e-4f).of(2.25f)
    }

    @Test
    fun aLetterWithTwoKeysCountsTheNearerOne() {
        val a = keys.tap('a', 50f, 75f)!!
        assertThat(a.excess('d')).isWithin(1e-4f).of(4f)
        val farD = keys.tap('d', 750f, 75f)!!
        assertWithMessage("typed on the right D, which is where it was meant").that(farD.excess('s')).isWithin(1e-4f).of(36f)
    }

    @Test
    fun aLetterWithoutAKeyHasNoPosition() {
        assertThat(s(0f).excess('é')).isNaN()
        assertThat(keys.tap('q', 0f, 0f)).isNull()
        assertThat(LetterKeys.of(emptyList()).tap('a', 0f, 0f)).isNull()
        assertWithMessage("no key for é: the letters decide, as before")
            .that(ChannelEditCost.cost("s", "é", weights, taps(s(0f)))).isEqualTo(letterCost('s', 'é'))
    }

    @Test
    fun aCapitalIsTheSameKey() {
        assertThat(keys.tap('S', 150f, 75f)!!.letter).isEqualTo('s')
    }

    @Test
    fun aNearMissCostsLessThanTheLettersAloneAndAClearPressMore() {
        val border = ChannelEditCost.cost("s", "d", weights, taps(s(50f)))
        val centre = ChannelEditCost.cost("s", "d", weights, taps(s(0f)))
        val away = ChannelEditCost.cost("s", "d", weights, taps(s(-45f)))
        assertThat(border).isWithin(1e-4f).of(weights.tapBaseCost)
        assertThat(border).isLessThan(letterCost('s', 'd') / 2)
        assertThat(centre).isGreaterThan(border)
        assertThat(away).isWithin(1e-4f).of(letterCost('s', 'd') + weights.tapSpellingCost)
    }

    @Test
    fun theLetterThatWasTypedIsFreeWhereverItWasTapped() {
        assertThat(ChannelEditCost.cost("s", "s", weights, taps(s(50f)))).isEqualTo(0f)
    }

    @Test
    fun tapsThatDoNotFitTheWordAreIgnored() {
        val plain = ChannelEditCost.cost("ss", "sd", weights)
        assertWithMessage("one tap for two letters").that(ChannelEditCost.cost("ss", "sd", weights, taps(s(50f)))).isEqualTo(plain)
        assertWithMessage("unknown position").that(ChannelEditCost.cost("ss", "sd", weights, taps(null, null))).isEqualTo(plain)
        assertWithMessage("a tap of another letter").that(ChannelEditCost.cost("as", "ad", weights, taps(s(50f), keys.tap('a', 50f, 75f)))).isEqualTo(plain)
    }

    @Test
    fun nearMissesAreTheTypedLetterAndTheKeysItAlmostHit() {
        assertThat(taps(s(50f), s(0f), null).nearMisses(0.5f).map { it.toSet() })
            .containsExactly(setOf('s', 'd'), setOf('s'), emptySet<Char>()).inOrder()
    }

    @Test
    fun theSamePressesAreEqualAndASecondPressIsNot() {
        val press = s(50f)
        assertThat(taps(press)).isEqualTo(taps(press))
        assertThat(taps(press)).isNotEqualTo(taps(s(50f)))
        assertThat(taps(press, null).take(1)).isEqualTo(taps(press))
    }
}
