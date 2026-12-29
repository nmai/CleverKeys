package tribixbite.cleverkeys.autocorrect

import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test
import tribixbite.cleverkeys.WordChars

/** Which marks complete a word, and which characters show that one did not ([CorrectionMarks]). */
class CorrectionMarksTest {

    @Test
    fun sentenceAndClosingMarksCompleteAWord() {
        for (c in ".,;:!?)\"”»…،؛؟।॥") assertWithMessage("$c").that(CorrectionMarks.completesWord(c)).isTrue()
    }

    @Test
    fun joinersOpenersAndTokenCharactersDoNot() {
        for (c in "'’-(/\\@#&=%~_ a1\n") assertWithMessage("$c").that(CorrectionMarks.completesWord(c)).isFalse()
    }

    @Test
    fun everySentenceEndCompletesAWord() {
        val ends = (Char.MIN_VALUE..Char.MAX_VALUE).filter(WordChars::isSentenceEnd)
        assertWithMessage("sentence ends that correct nothing").that(ends.filterNot(CorrectionMarks::completesWord)).isEmpty()
    }

    @Test
    fun onlyThePeriodAndTheColonWaitForTheNextCharacter() {
        val tentative = (Char.MIN_VALUE..Char.MAX_VALUE).filter(CorrectionMarks::isTentative)
        assertWithMessage("tentative marks").that(tentative).containsExactly('.', ':')
        assertWithMessage("each completes a word").that(tentative.all(CorrectionMarks::completesWord)).isTrue()
    }

    @Test
    fun lettersDigitsAndAddressCharactersContinueAToken() {
        for (c in "cC8é/\\@#&=%~_-") assertWithMessage("$c").that(CorrectionMarks.continuesToken(c)).isTrue()
        for (c in " \n.,:)\"'!") assertWithMessage("$c").that(CorrectionMarks.continuesToken(c)).isFalse()
    }

    @Test
    fun theMarkItselfIsNotPartOfTheTokenItEnds() {
        fun nonProse(text: String) = AutocorrectContextGuard.isNonProseContext(text, separator = text.last())
        assertWithMessage("a sentence's last word").that(nonProse("on teh.")).isFalse()
        assertWithMessage("a question's").that(nonProse("teh?")).isFalse()
        assertWithMessage("a domain").that(nonProse("see foo.teh.")).isTrue()
        assertWithMessage("a path").that(nonProse("src/teh:")).isTrue()
    }
}
