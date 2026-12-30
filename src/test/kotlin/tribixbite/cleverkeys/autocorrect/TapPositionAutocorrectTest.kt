package tribixbite.cleverkeys.autocorrect

import android.content.Context
import android.util.Log
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import org.junit.AfterClass
import org.junit.BeforeClass
import org.junit.Test
import tribixbite.cleverkeys.BigramModel
import tribixbite.cleverkeys.Config
import tribixbite.cleverkeys.ShippedTapDictionary
import tribixbite.cleverkeys.StaticContextLm
import tribixbite.cleverkeys.WordPredictor
import java.io.File
import java.util.concurrent.atomic.AtomicReference

/**
 * Production `WordPredictor.autoCorrect` on the shipped English dictionary, told where the taps
 * landed. Each case types the same letters and moves only the finger. Harness: [MaxCorrectionCostTest].
 */
class TapPositionAutocorrectTest {

    /** [typed] with every tap on its key's centre, except that a letter in [toward] was tapped by the border with that key. */
    private fun taps(typed: String, vararg toward: Pair<Int, Char>): WordTaps {
        val near = toward.toMap()
        return WordTaps(typed.mapIndexed { i, c ->
            val (x, y) = centres[c]?.single() ?: return@mapIndexed null
            val (tx, ty) = near[i]?.let { centres.getValue(it).single() } ?: (x to y)
            keys.tap(c, x + (tx - x) * 0.45f, y + (ty - y) * 0.45f)
        })
    }

    private val off = AutocorrectTuning.DEFAULT.copy(tapPositionsEnabled = false)

    @Test
    fun theFingerDecidesWhichLetterWasMeant() {
        assertThat(predictor.autoCorrect("weat", taps("weat", 3 to 'r'))).isEqualTo("wear")
        assertThat(predictor.autoCorrect("weat", taps("weat", 2 to 's'))).isEqualTo("west")
        assertThat(predictor.autoCorrect("Weat", taps("weat", 2 to 's'))).isEqualTo("West")
        assertThat(predictor.autoCorrect("gome", taps("gome", 0 to 'h'))).isEqualTo("home")
        assertThat(predictor.autoCorrect("gome", taps("gome", 2 to 'n'))).isEqualTo("gone")
    }

    @Test
    fun aShortWordWithTwoNearMissesIsStillFound() {
        assertThat(predictor.autoCorrect("rge", taps("rge", 0 to 't', 1 to 'h'))).isEqualTo("the")
        assertWithMessage("two clear presses are two wrong letters of three, as before")
            .that(predictor.autoCorrect("rge", taps("rge"))).isNotEqualTo("the")
    }

    @Test
    fun aRepeatedLetterMayBeANearMissInstead() {
        assertThat(predictor.autoCorrect("goos", taps("goos", 3 to 'd'))).isEqualTo("good")
        assertThat(predictor.autoCorrect("haa", taps("haa", 2 to 's'))).isEqualTo("has")
        assertWithMessage("a key that really repeated").that(predictor.autoCorrect("gamees", taps("gamees"))).isEqualTo("games")
        assertThat(predictor.autoCorrect("embeer", taps("embeer"))).isEqualTo("ember")
    }

    @Test
    fun theBaseOfAPossessiveKeepsItsTaps() {
        assertThat(predictor.autoCorrect("weat's", taps("weat's", 2 to 's'))).isEqualTo("west's")
        assertThat(predictor.autoCorrect("weat's", taps("weat's", 3 to 'r'))).isEqualTo("wear's")
    }

    @Test
    fun aWordInTheDictionaryIsLeftAloneWhereverItWasTapped() {
        assertThat(predictor.autoCorrect("for", taps("for", 2 to 't'))).isEqualTo("for")
    }

    /** The previous word ([AutocorrectSentenceContext]) and the taps price the same candidates. */
    @Test
    fun thePreviousWordStillChoosesWhenTheTapsAreKnown() {
        assertThat(predictor.autoCorrect("ony", taps("ony"))).isNotEqualTo("only")
        assertThat(predictor.autoCorrect("ony", taps("ony"), "we")).isEqualTo("only")
        // A finger beside the right key outweighs a likely phrase.
        assertThat(predictor.autoCorrect("weat", taps("weat", 3 to 'r'), "the")).isEqualTo("wear")
    }

    @Test
    fun switchedOffTheTapsChangeNothing() {
        for ((typed, tapped) in listOf(
            "gome" to taps("gome", 2 to 'n'), "rge" to taps("rge", 0 to 't', 1 to 'h'), "goos" to taps("goos", 3 to 'd'),
        )) {
            assertThat(predictor.autoCorrect(typed, off, taps = tapped)).isEqualTo(predictor.autoCorrect(typed))
        }
    }

    @Test
    fun theOlderRankingIgnoresTheTaps() {
        val band = AutocorrectTuning.DEFAULT.copy(ranking = AutocorrectRanking.BAND)
        for ((typed, tapped) in listOf("rge" to taps("rge", 0 to 't', 1 to 'h'), "goos" to taps("goos", 3 to 'd'))) {
            assertThat(predictor.autoCorrect(typed, band, taps = tapped)).isEqualTo(predictor.autoCorrect(typed, band))
        }
    }

    companion object {
        private lateinit var predictor: WordPredictor

        /** QWERTY with keys 1 wide and 1.5 high. */
        private val centres = listOf("qwertyuiop" to 0f, "asdfghjkl" to 0.5f, "zxcvbnm" to 1.5f)
            .flatMapIndexed { row, (letters, shift) -> letters.mapIndexed { i, c -> c to listOf((i + shift) to row * 1.5f) } }.toMap()
        private val keys = LetterKeys(centres, 1f)

        @JvmStatic
        @BeforeClass
        fun setUpClass() {
            mockkStatic(Log::class)
            every { Log.d(any(), any()) } returns 0
            every { Log.i(any(), any()) } returns 0
            every { Log.w(any(), any<String>()) } returns 0
            every { Log.e(any(), any()) } returns 0
            every { Log.e(any(), any(), any()) } returns 0

            val loaded = ShippedTapDictionary.withContractionAliases()
            val config = org.objenesis.ObjenesisStd().newInstance(Config::class.java).apply {
                autocorrect_enabled = true
                autocorrect_min_word_length = 2
                autocorrect_char_match_threshold = 0.65f
                autocorrect_max_length_diff = 2
                autocorrect_confidence_min_frequency = FrequencyFloor.SLIDER_MIN
                autocorrect_prefix_length = 0
                swipe_debug_detailed_logging = false
            }
            predictor = org.objenesis.ObjenesisStd().newInstance(WordPredictor::class.java)
            setField("dictionary", AtomicReference(loaded.dictionary))
            setField("contractionAliases", loaded.aliases)
            setField("customAndUserWords", emptySet<String>())
            setField("disabledWords", mutableSetOf<String>())
            setField("config", config)
            setField("cachedMaxFreqForSize", -1)
            setField("context", mockk<Context>(relaxed = true))
            setField("secondaryLanguageCode", "none")
            setField("currentLanguage", "en")
            setField("dictionaryLanguageOrNull", "en")
            val lm = StaticContextLm.parse(File("src/main/assets/lm_swipe/en.cklm").readBytes()).withReplaceAliases(loaded.aliases)
            setField("bigramModel", mockk<BigramModel>(relaxed = true) { every { swipeLmFor(any(), "en") } returns lm })
        }

        @JvmStatic
        @AfterClass
        fun tearDownClass() = unmockkStatic(Log::class)

        private fun setField(name: String, value: Any?) {
            val field = WordPredictor::class.java.getDeclaredField(name)
            field.isAccessible = true
            field.set(predictor, value)
        }
    }
}
