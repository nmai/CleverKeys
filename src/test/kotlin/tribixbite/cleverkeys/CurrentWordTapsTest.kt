package tribixbite.cleverkeys

import android.util.Log
import android.view.inputmethod.InputConnection
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import org.junit.After
import org.junit.Before
import org.junit.Test
import tribixbite.cleverkeys.autocorrect.LetterKeys
import tribixbite.cleverkeys.autocorrect.LetterTap

/**
 * [PredictionContextTracker] keeps one tap per character of the word being typed. A tap on the wrong
 * character would make autocorrect confidently wrong, so every way the word changes is covered.
 */
class CurrentWordTapsTest {

    private val keys = LetterKeys(('a'..'z').associateWith { listOf((it - 'a') * 100f to 0f) }, 100f)
    private val tracker = PredictionContextTracker()

    @Before
    fun setUp() {
        mockkStatic(Log::class)
        every { Log.d(any(), any<String>()) } returns 0
    }

    @After
    fun tearDown() = unmockkAll()

    private fun type(word: String): List<LetterTap> = word.map { c ->
        val tap = keys.tap(c, (c.lowercaseChar() - 'a') * 100f, 0f)!!
        tracker.offerTap(tap)
        tracker.appendToCurrentWord("$c")
        tracker.offerTap(null)
        tap
    }

    private fun held(): List<LetterTap?> = tracker.getCurrentWordTaps()?.let { t -> List(t.size) { t[it] } } ?: emptyList()

    private fun sync(before: String) {
        val ic = mockk<InputConnection>()
        every { ic.getTextBeforeCursor(any(), any()) } returns before
        every { ic.getTextAfterCursor(any(), any()) } returns ""
        tracker.synchronizeWithCursor(ic)
        assertThat(tracker.getCurrentWord()).isEqualTo(before.substringAfterLast(' '))
    }

    @Test
    fun eachLetterKeepsItsOwnTap() {
        val taps = type("Cat")
        assertThat(held()).containsExactlyElementsIn(taps).inOrder()
    }

    @Test
    fun aLetterThatDidNotComeFromTheKeyHasNoTap() {
        val c = type("c").single()
        tracker.offerTap(keys.tap('a', 0f, 0f))
        tracker.appendToCurrentWord("á")
        assertWithMessage("the offer ends with the character it led to").that(held()).containsExactly(c, null).inOrder()
        tracker.appendToCurrentWord("a")
        assertThat(held()).containsExactly(c, null, null).inOrder()
    }

    @Test
    fun backspaceTakesTheLastTapWithTheLetter() {
        val taps = type("cat")
        tracker.deleteLastChar()
        assertThat(held()).containsExactly(taps[0], taps[1]).inOrder()
        val r = type("r").single()
        assertThat(held()).containsExactly(taps[0], taps[1], r).inOrder()
    }

    @Test
    fun theEditorsEchoOfTheTypedWordKeepsTheTaps() {
        val taps = type("cat")
        sync("a cat")
        assertThat(held()).containsExactlyElementsIn(taps).inOrder()
    }

    @Test
    fun lettersTypedOntoAWordInTheEditorLineUpWithTheirOwnCharacters() {
        val s = type("s").single()
        sync("cats")
        assertThat(held()).containsExactly(null, null, null, s).inOrder()
    }

    @Test
    fun anotherWordUnderTheCaretHasNoTaps() {
        type("cat")
        sync("the dog")
        assertThat(tracker.getCurrentWordTaps()).isNull()
        val s = type("s").single()
        assertThat(held()).containsExactly(null, null, null, s).inOrder()
    }

    @Test
    fun aNewWordStartsWithoutTaps() {
        type("cat")
        tracker.clearCurrentWord()
        assertThat(tracker.getCurrentWordTaps()).isNull()
        val d = type("d").single()
        assertThat(held()).containsExactly(d)
    }
}
