package tribixbite.cleverkeys

import android.content.res.Resources
import android.os.Handler
import android.text.InputType
import android.util.Log
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import com.google.common.truth.Truth.assertWithMessage
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import io.mockk.verifyOrder
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.objenesis.ObjenesisStd
import tribixbite.cleverkeys.autocorrect.AutocorrectMemo

/**
 * "Correct Before Punctuation": a period, comma or other mark corrects the typed word before it
 * with the word space would commit.
 *
 * Mock tier. REAL: [SuggestionHandler]'s typing, Backspace and undo bodies (Objenesis-allocated),
 * [KeyEventHandler]'s Backspace undo, the tracker, the shared resolver and guards. The predictor is
 * a mock with a few corrections; the editor is a StringBuilder with the caret at its end.
 */
class PunctuationCorrectionTest {

    private val objenesis = ObjenesisStd()

    private lateinit var config: Config
    private lateinit var tracker: PredictionContextTracker
    private lateinit var predictor: WordPredictor
    private lateinit var bar: SuggestionBar
    private lateinit var ic: InputConnection
    private lateinit var handler: SuggestionHandler
    private lateinit var keys: KeyEventHandler

    private val editor = StringBuilder()
    private var barWords: List<String> = emptyList()
    private lateinit var info: EditorInfo

    @Before
    fun setup() {
        mockkStatic(Log::class)
        every { Log.d(any(), any<String>()) } returns 0
        every { Log.d(any(), any<String>(), any()) } returns 0
        every { Log.i(any(), any<String>()) } returns 0
        every { Log.w(any(), any<String>()) } returns 0
        every { Log.w(any(), any<String>(), any()) } returns 0
        every { Log.e(any(), any<String>()) } returns 0
        every { Log.e(any(), any<String>(), any()) } returns 0

        mockkObject(Config.Companion)
        config = mockk(relaxed = true)
        config.word_prediction_enabled = true
        config.autocorrect_enabled = true
        config.autocorrect_on_punctuation = true
        config.autocapitalize_i_words = true
        config.backspace_undo_autocorrect = true
        config.show_exact_typed_word = false
        config.next_word_prediction_enabled = false
        config.on_device_learning_enabled = false
        config.custom_terminal_packages = emptySet()
        config.primary_language = "en"
        every { Config.globalConfig() } returns config
        every { Config.globalConfigOrNull() } returns config

        tracker = PredictionContextTracker()

        predictor = mockk(relaxed = true)
        every { predictor.predictWordsWithContext(any(), any()) } answers {
            WordPredictor.PredictionResult(listOf(firstArg<String>()), listOf(10))
        }
        val corrections = mapOf("teh" to "the", "Teh" to "The", "helo" to "hello", "wrold" to "world")
        every { predictor.autoCorrect(any()) } answers { corrections[firstArg<String>()] ?: firstArg() }
        every { predictor.autoCorrectAfter(any(), any()) } answers { corrections[firstArg<String>()] ?: firstArg() }
        every { predictor.isInDictionary(any()) } returns true
        every { predictor.isInDictionary(any(), any()) } returns true
        every { predictor.correctionLanguages() } returns setOf("en")
        val coordinator = mockk<PredictionCoordinator>(relaxed = true)
        every { coordinator.getWordPredictor() } returns predictor
        every { coordinator.getDictionaryManager() } returns null

        barWords = emptyList()
        bar = mockk(relaxed = true)
        every { bar.getMetaForSuggestion(any()) } returns null
        every { bar.setSuggestionsWithScores(any(), any(), any(), any(), any()) } answers {
            barWords = firstArg<List<String>>().toList()
        }
        every { bar.clearSuggestions() } answers { barWords = emptyList() }

        editor.setLength(0)
        ic = mockk(relaxed = true)
        every { ic.getTextBeforeCursor(any(), any()) } answers {
            editor.substring(maxOf(0, editor.length - firstArg<Int>()))
        }
        every { ic.getTextAfterCursor(any(), any()) } returns ""
        every { ic.getSelectedText(any()) } returns null
        every { ic.commitText(any(), any()) } answers { editor.append(firstArg<CharSequence>()); true }
        every { ic.deleteSurroundingText(any(), any()) } answers {
            editor.setLength(maxOf(0, editor.length - firstArg<Int>())); true
        }
        every { ic.getCursorCapsMode(any()) } returns 0

        val contractions = mockk<ContractionManager>(relaxed = true)
        every { contractions.isKnownContraction(any()) } returns false
        every { contractions.getNonPairedMapping(any()) } returns null
        every { contractions.getPairedContractions(any()) } returns emptyList()

        val main = mockk<Handler>(relaxed = true)
        every { main.post(any()) } answers { firstArg<Runnable>().run(); true }

        handler = objenesis.newInstance(SuggestionHandler::class.java)
        handler.setField("contextTracker", tracker)
        handler.setField("predictionCoordinator", coordinator)
        handler.setField("suggestionBar", bar)
        handler.setField("config", config)
        handler.setField("contractionManager", contractions)
        handler.setField("keyeventhandler", mockk<KeyEventHandler>(relaxed = true))
        handler.setField("predictionTasks", mockk<PredictionTaskRunner>(relaxed = true))
        handler.setField("mainHandler", main)
        handler.setField("fieldAllowsPersonalizedLearning", true)
        handler.setField("autocorrectMemo", AutocorrectMemo())

        info = field()
        val recv = mockk<KeyEventHandler.IReceiver>(relaxed = true)
        every { recv.getHandler() } returns mockk<Handler>(relaxed = true)
        every { recv.isClipboardTagMode() } returns false
        every { recv.isClipboardEditMode() } returns false
        every { recv.isClipboardSearchMode() } returns false
        every { recv.isEmojiPaneOpen() } returns false
        every { recv.isGifPaneOpen() } returns false
        every { recv.getCurrentInputConnection() } returns ic
        every { recv.getCurrentEditorInfo() } answers { info }
        every { recv.getLastAutoInsertedWord() } answers { tracker.getLastAutoInsertedWord() }
        every { recv.getLastAutocorrectOriginalWord() } answers { tracker.backspaceAutocorrectUndoOriginal() }
        every { recv.clearAutocorrectUndoState() } answers {
            tracker.clearAutocorrectTracking()
            tracker.clearLastAutoInsertedWord()
        }
        every { recv.handle_backspace() } answers { handler.handleBackspace(ic, info) }
        keys = KeyEventHandler(recv)
        keys.learningHooks = handler
    }

    @After
    fun teardown() = unmockkAll()

    // ------------------------------------------------------------------ fixtures

    private fun field(variation: Int = 0, pkg: String = "com.example.chat"): EditorInfo =
        objenesis.newInstance(EditorInfo::class.java).apply {
            packageName = pkg
            inputType = InputType.TYPE_CLASS_TEXT or variation
        }

    /** Types like the keyboard does: each character reaches the editor, then the handler sees it. */
    private fun type(text: String) {
        for (c in text) {
            editor.append(c)
            handler.handleRegularTyping(c.toString(), ic, info)
        }
    }

    private fun typed(text: String): String {
        editor.setLength(0)
        tracker.clearAll()
        type(text)
        return editor.toString()
    }

    /**
     * Backspace: the real undo when it applies. Otherwise the key event the app would get is a
     * plain deletion here (android.view.KeyEvent is a stub), with the report that follows it.
     */
    private fun backspace() {
        val undo = KeyEventHandler::class.java.getDeclaredMethod("handleBackspaceUndoAutocorrect")
        undo.isAccessible = true
        if (undo.invoke(keys) as Boolean) return
        editor.setLength(maxOf(0, editor.length - 1))
        handler.handleBackspace(ic, info)
    }

    private fun tap(word: String) =
        handler.onSuggestionSelected(word, ic, info, mockk<Resources>(relaxed = true), isManualSelection = true)

    // ------------------------------------------------------------------ the correction

    @Test
    fun everyMarkCorrectsTheWordBeforeIt() {
        for (mark in ".,;:!?)\"”»…") {
            assertWithMessage("`teh` + `%s`", mark).that(typed("on teh$mark")).isEqualTo("on the$mark")
        }
    }

    @Test
    fun theTypedCapitalIsKept() {
        assertWithMessage("title case").that(typed("Teh, ")).isEqualTo("The, ")
    }

    @Test
    fun aMarkCommitsWhatTheSpaceWould() {
        assertWithMessage("space").that(typed("helo ")).isEqualTo("hello ")
        assertWithMessage("comma, then the sentence goes on").that(typed("helo, wrold. ")).isEqualTo("hello, world. ")
        assertWithMessage("a known word").that(typed("fine, ")).isEqualTo("fine, ")
    }

    @Test
    fun characterThatJoinsOrStartsATokenCorrectsNothing() {
        for (c in "'’-(/@_#1") {
            assertWithMessage("`teh` + `%s`", c).that(typed("teh$c")).isEqualTo("teh$c")
        }
    }

    @Test
    fun theSwitchTurnsItOffAndLeavesTheSpaceAlone() {
        config.autocorrect_on_punctuation = false
        assertWithMessage("comma").that(typed("teh,")).isEqualTo("teh,")
        assertWithMessage("period").that(typed("so do i.")).isEqualTo("so do i.")
        assertWithMessage("space").that(typed("teh ")).isEqualTo("the ")
    }

    @Test
    fun autocorrectOffCorrectsNothingAtAMark() {
        config.autocorrect_enabled = false
        assertWithMessage("comma").that(typed("teh,")).isEqualTo("teh,")
    }

    // ------------------------------------------------------------------ where it stays out

    @Test
    fun anAddressFieldAndATerminalAreLeftAlone() {
        for (variation in listOf(InputType.TYPE_TEXT_VARIATION_URI, InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)) {
            info = field(variation)
            assertWithMessage("field 0x%s", Integer.toHexString(variation)).that(typed("helo.")).isEqualTo("helo.")
        }
        info = field(pkg = "com.termux")
        assertWithMessage("terminal").that(typed("teh;")).isEqualTo("teh;")
    }

    @Test
    fun aWordInsideAnAddressOrPathIsLeftAlone() {
        for (text in listOf("foo.teh, ", "https://teh. ", "@teh, ", "src/teh: ", "3teh, ")) {
            assertWithMessage(text).that(typed(text)).isEqualTo(text)
        }
    }

    // ------------------------------------------------------------------ a period inside a token

    @Test
    fun aTokenThatGoesOnAfterThePeriodGetsItsLettersBack() {
        assertWithMessage("corrected at the period").that(typed("see helo.")).isEqualTo("see hello.")
        type("c")
        assertWithMessage("the next letter shows an address").that(editor.toString()).isEqualTo("see helo.c")
        assertWithMessage("no undo left behind").that(tracker.getLastAutocorrectOriginalWord()).isNull()
        assertWithMessage("the letter starts the next piece").that(tracker.getCurrentWord()).isEqualTo("c")
        type("om ")
        assertWithMessage("the rest is typed as is").that(editor.toString()).isEqualTo("see helo.com ")
        verify(exactly = 1) { predictor.rollbackCommittedWord("hello", any()) }
    }

    @Test
    fun aColonThatContinuesATokenGivesTheLettersBackToo() {
        assertWithMessage("a port").that(typed("helo:8")).isEqualTo("helo:8")
        assertWithMessage("a scheme").that(typed("helo://")).isEqualTo("helo://")
        assertWithMessage("a list").that(typed("helo: ")).isEqualTo("hello: ")
        assertWithMessage("a smiley").that(typed("helo:)")).isEqualTo("hello:)")
    }

    @Test
    fun aLetterAfterACommaKeepsTheCorrection() {
        assertWithMessage("a forgotten space").that(typed("teh,wrold ")).isEqualTo("the,world ")
    }

    @Test
    fun anEllipsisKeepsTheCorrection() {
        assertWithMessage("three periods").that(typed("teh...")).isEqualTo("the...")
        type("a")
        assertWithMessage("and a letter after them").that(editor.toString()).isEqualTo("the...a")
    }

    // ------------------------------------------------------------------ the capital I

    @Test
    fun iStandingAloneGetsItsCapital() {
        assertWithMessage("end of a sentence").that(typed("so do i. ")).isEqualTo("so do I. ")
        assertWithMessage("before a comma").that(typed("i, too")).isEqualTo("I, too")
    }

    @Test
    fun iInsideAnAbbreviationOrANumberingStaysSmall() {
        for (text in listOf("i.e. ", "a.i. ", "(i) ", "x/i, ")) {
            assertWithMessage(text).that(typed(text)).isEqualTo(text)
        }
    }

    // ------------------------------------------------------------------ undo

    @Test
    fun theBarOffersTheTypedWordAndATapRestoresItBeforeTheMark() {
        typed("on teh,")
        assertWithMessage("the undo pair").that(barWords).containsExactly("teh", "the").inOrder()
        tap("teh")
        assertWithMessage("restored, the comma kept").that(editor.toString()).isEqualTo("on teh,")
    }

    @Test
    fun theBarOfferOutlivesTheSpaceAfterTheMark() {
        typed("on teh, ")
        assertWithMessage("still offered").that(barWords).containsExactly("teh", "the").inOrder()
        tap("teh")
        assertWithMessage("restored, comma and space kept").that(editor.toString()).isEqualTo("on teh, ")
        assertWithMessage("the add offer follows").that(barWords).containsExactly(Suggestion.AddToDictionary("teh").wire)
    }

    /** The caret sync after every key asks whether the correction still stands before the caret. */
    @Test
    fun theCaretSyncKeepsTheOfferOnlyWhileTheCorrectionStandsBeforeTheCaret() {
        for (text in listOf("on teh ", "on teh,", "on teh, ", "on teh. ")) {
            typed(text)
            assertWithMessage("kept after `%s`", text).that(handler.dropUndoPairTheCaretLeft(ic, info)).isFalse()
            assertWithMessage("still offered after `%s`", text).that(barWords).containsExactly("teh", "the").inOrder()
            editor.setLength(editor.length - 1)
            assertWithMessage("the caret left the end of `%s`", text)
                .that(handler.dropUndoPairTheCaretLeft(ic, info)).isTrue()
        }
        typed("on teh, ")
        every { ic.getSelectedText(any()) } returns "on"
        assertWithMessage("text is selected").that(handler.dropUndoPairTheCaretLeft(ic, info)).isTrue()
    }

    @Test
    fun aTapAfterTheTextChangedWritesNothing() {
        typed("on teh, ")
        editor.append("app text ")
        tap("teh")
        assertWithMessage("not our text any more").that(editor.toString()).isEqualTo("on the, app text ")
        assertWithMessage("the stale offer is gone").that(barWords).isEmpty()
    }

    @Test
    fun backspaceRightAfterTheMarkRestoresTheTypedWord() {
        for (mark in ".,!") {
            typed("on teh$mark")
            backspace()
            assertWithMessage("undone before `%s`", mark).that(editor.toString()).isEqualTo("on teh$mark")
            backspace()
            assertWithMessage("the next one deletes the mark").that(editor.toString()).isEqualTo("on teh")
        }
    }

    @Test
    fun backspaceAfterTheSpaceDeletesAsUsual() {
        // Changing the comma into a period: "the, " → "the." must not bring the typo back.
        typed("on teh, ")
        backspace()
        assertWithMessage("the space").that(editor.toString()).isEqualTo("on the,")
        assertWithMessage("the offer ends with it").that(barWords).isEmpty()
        backspace()
        assertWithMessage("the comma").that(editor.toString()).isEqualTo("on the")
    }

    @Test
    fun aWordRestoredByBackspaceIsNotCorrectedAgainByTheNextMark() {
        typed("teh.")
        backspace()
        type(". ")
        assertWithMessage("kept as the user asked").that(editor.toString()).isEqualTo("teh.. ")
    }

    // ------------------------------------------------------------------ learning

    @Test
    fun aSentenceEndClosesTheLearningWindowAfterTheCorrectedWord() {
        typed("on teh.")
        verifyOrder {
            predictor.addWordToContext("the", any())
            predictor.onSentenceBoundary()
        }
        verify(exactly = 0) { predictor.addWordToContext("teh", any()) }
    }

    @Test
    fun aCommaLeavesTheLearningWindowOpen() {
        typed("on teh, ")
        verify(exactly = 1) { predictor.addWordToContext("the", any()) }
        verify(exactly = 0) { predictor.onSentenceBoundary() }
    }

    private fun Any.setField(name: String, value: Any?) {
        var cls: Class<*>? = javaClass
        while (cls != null) {
            val f = cls.declaredFields.firstOrNull { it.name == name }
            if (f != null) {
                f.isAccessible = true
                f.set(this, value)
                return
            }
            cls = cls.superclass
        }
        throw AssertionError("field '$name' not found on ${javaClass.simpleName}")
    }
}
