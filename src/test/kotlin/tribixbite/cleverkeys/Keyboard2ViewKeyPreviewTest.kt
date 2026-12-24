package tribixbite.cleverkeys

import android.util.Log
import android.view.MotionEvent
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.runs
import io.mockk.slot
import io.mockk.spyk
import io.mockk.unmockkAll
import io.mockk.verify
import io.mockk.verifyOrder
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.objenesis.ObjenesisStd
import tribixbite.cleverkeys.popover.SubkeyPopoverState
import tribixbite.cleverkeys.theme.KeyboardLooks
import tribixbite.cleverkeys.theme.LookPopupColors

/**
 * When the real [Keyboard2View] shows a look's key-press preview, where it puts it and when it
 * ends it. How long a preview lingers is `KeyPreviewsTest`'s; the drawing needs a device Canvas.
 *
 * Harness: the [Keyboard2ViewContinuousLifecycleTest] idiom, a real view allocated without its
 * constructor and spied, its own [Pointers] and [KeyPreviewOverlay] mocked.
 */
class Keyboard2ViewKeyPreviewTest {

    private val objenesis = ObjenesisStd()
    private lateinit var view: Keyboard2View
    private lateinit var overlay: KeyPreviewOverlay
    private lateinit var pointers: Pointers

    private fun key(vararg values: KeyValue?) =
        KeyboardData.Key(values.toList() + List(9 - values.size) { null }, null, 0, 1f, 0f, null)

    private val a = KeyValue.makeCharKey('a')
    private val b = KeyValue.makeCharKey('b')
    private val topKey = key(a)
    private val lowKey = key(b)
    private val space = key(KeyValue.makeCharKey(' '))
    private val shift = key(KeyValue.getKeyByName("shift"))

    private companion object {
        const val ROW = 150f
        const val GAP = 30f
        const val STRIP = 200f
    }

    @Before
    fun setup() {
        mockkStatic(Log::class)
        every { Log.d(any(), any<String>()) } returns 0
        every { Log.w(any(), any<String>()) } returns 0
        overlay = mockk(relaxed = true) { every { roomAbove } returns STRIP }
        pointers = mockk(relaxed = true) {
            every { pressedValue(any()) } returns a
            every { dropStalePointers() } returns false
        }
        view = spyk(objenesis.newInstance(Keyboard2View::class.java))
        every { view.invalidate() } just runs
        every { view.width } returns 1000
        every { view.background } returns null
        view.setField("_pointers", pointers)
        view.setField("_keyPreviews", overlay)
        view.setField("_theme", look())
        view.setField("_tc", computed())
        view.setField("_keyWidth", 100f)
        view.setField("_mainLabelSize", 60f)
        view.setField("_functionLabelScale", 1f)
        useConfig(previewOn = true)
        // Rows of 150 px: `a` on the first, `b` with space and Shift on the second.
        val rows = listOf(KeyboardData.Row(listOf(topKey), 1f, 0f), KeyboardData.Row(listOf(lowKey, space, shift), 1f, 0f))
        view.setField("_keyboard", objenesis.newInstance(KeyboardData::class.java).apply { setField("rows", rows) })
    }

    @After
    fun teardown() = unmockkAll()

    private fun look() = objenesis.newInstance(Theme::class.java).apply {
        setField("lookPreview", KeyboardLooks.gboardLook.preview)
        setField("lookPopupColors", LookPopupColors.of(KeyboardLooks.gboardLook.dark))
        setField("density", 3f)
    }

    private fun computed() = objenesis.newInstance(Theme.Computed::class.java).apply {
        setField("row_height", ROW)
        setField("vertical_margin", GAP)
        setField("horizontal_margin", GAP)
        val frame = mockk<Theme.Computed.Key>(relaxed = true) { every { label_paint(any(), any(), any()) } returns mockk(relaxed = true) }
        setField("key", frame)
        setField("key_activated", frame)
    }

    private fun useConfig(previewOn: Boolean) {
        val config = objenesis.newInstance(Config::class.java)
        config.setField("snapshot", testConfigSnapshot(marginTop = 0f, look_key_preview = previewOn))
        view.setField("_config", config)
    }

    private fun touch(action: Int, x: Float = 50f, y: Float = 75f, pointer: Int = 0): MotionEvent = mockk(relaxed = true) {
        every { actionMasked } returns action
        every { actionIndex } returns 0
        every { pointerCount } returns 1
        every { historySize } returns 0
        every { getPointerId(any()) } returns pointer
        every { getX(any()) } returns x
        every { getY(any()) } returns y
    }

    private fun shownFor(x: Float, y: Float): KeyPreviewOverlay.Item {
        val item = slot<KeyPreviewOverlay.Item>()
        view.onTouch(view, touch(MotionEvent.ACTION_DOWN, x, y))
        verify { overlay.show(0, any(), capture(item)) }
        return item.captured
    }

    @Test
    fun aTopRowPreviewRisesOverTheStripAboveTheKeys() {
        val f = shownFor(50f, 75f).frame
        val keyTop = GAP / 2f
        assertWithMessage("above the keyboard's own top edge").that(f.headTop).isLessThan(0f)
        assertWithMessage("but inside the window").that(f.headTop).isAtLeast(-STRIP)
        assertWithMessage("clear of the finger: its foot only overlaps the key's top edge")
            .that(f.headBottom).isLessThan(keyTop + (ROW - GAP) / 2f)
    }

    @Test
    fun withNoRoomAboveATopRowPreviewStaysInsideTheKeyboard() {
        every { overlay.roomAbove } returns 0f
        assertThat(shownFor(50f, 75f).frame.headTop).isAtLeast(0f)
    }

    @Test
    fun aPreviewSitsOnTheKeyAsDrawnInsideItsGaps() {
        every { pointers.pressedValue(any()) } returns b
        val item = shownFor(50f, 225f)
        assertThat(item.value).isEqualTo(b)
        val keyW = 100f - GAP
        val keyH = ROW - GAP
        val p = KeyboardLooks.gboardLook.preview
        assertThat(item.frame.headRight - item.frame.headLeft).isWithin(0.01f).of(keyW * p.widthScale)
        assertThat(item.frame.headBottom - item.frame.headTop).isWithin(0.01f).of(keyH * p.heightScale)
        assertWithMessage("its foot is a sixth of the key below the key's top edge")
            .that(item.frame.headBottom).isWithin(0.01f).of(ROW + GAP / 2f + keyH / 6f)
    }

    @Test
    fun onlyCharacterKeysShowOneAndOnlyWhenTurnedOn() {
        view.onTouch(view, touch(MotionEvent.ACTION_DOWN, 150f, 225f)) // space
        view.onTouch(view, touch(MotionEvent.ACTION_DOWN, 250f, 225f)) // Shift
        useConfig(previewOn = false)
        view.onTouch(view, touch(MotionEvent.ACTION_DOWN, 50f, 75f))
        useConfig(previewOn = true)
        view.setField("_theme", objenesis.newInstance(Theme::class.java)) // not a look
        view.onTouch(view, touch(MotionEvent.ACTION_DOWN, 50f, 75f))
        verify(exactly = 0) { overlay.show(any(), any(), any()) }
    }

    @Test
    fun aReleaseReportsWhatItTyped() {
        every { pointers.onTouchUp(0, any(), any()) } answers { view.onPointerUp(a, Pointers.Modifiers.EMPTY) }
        every { view["updateFlags"]() } returns Unit
        view.onTouch(view, touch(MotionEvent.ACTION_UP))
        verify(exactly = 1) { overlay.release(0, a) }

        every { pointers.onTouchUp(1, any(), any()) } just runs // a word swipe types no key
        view.onTouch(view, touch(MotionEvent.ACTION_UP, pointer = 1))
        verify(exactly = 1) { overlay.release(1, null) }
    }

    @Test
    fun aReleaseWhoseKeyActionThrowsStillEndsThePreview() {
        every { pointers.onTouchUp(any(), any(), any()) } throws IllegalStateException("key action")
        runCatching { view.onTouch(view, touch(MotionEvent.ACTION_UP)) }
        verify(exactly = 1) { overlay.release(0, null) }
    }

    @Test
    fun aFirstFingerDropsWhatALostReleaseLeftHeldAndASecondDoesNot() {
        view.onTouch(view, touch(MotionEvent.ACTION_DOWN))
        verifyOrder { overlay.dropHeld(); overlay.show(0, any(), any()) }
        view.onTouch(view, touch(MotionEvent.ACTION_POINTER_DOWN, pointer = 1))
        verify(exactly = 1) { overlay.dropHeld() }
    }

    @Test
    fun aCancelTheHoldPopoverAndAWordSwipeEndItAtOnce() {
        view.onTouch(view, touch(MotionEvent.ACTION_CANCEL))
        verify(exactly = 1) { overlay.clear() }

        view.onSubkeyPopoverShow(mockk<SubkeyPopoverState>(relaxed = true))
        verify(exactly = 2) { overlay.clear() }

        val recognizer = mockk<ImprovedSwipeGestureRecognizer>(relaxed = true)
        every { recognizer.isSwipeTyping() } returns false
        view.onSwipeMove(50f, 75f, recognizer)
        verify(exactly = 2) { overlay.clear() }
        every { recognizer.isSwipeTyping() } returns true
        view.onSwipeMove(50f, 75f, recognizer)
        verify(exactly = 3) { overlay.clear() }
    }

    /**
     * Whatever drops the presses drops their previews: a reset (another layout, a refreshed setting,
     * a new field), a chosen suggestion. A hidden window: `KeyboardWindowHiddenStopsBackdropTest`.
     */
    @Test
    fun aResetAndAChosenSuggestionEndIt() {
        every { view.requestLayout() } just runs
        every { view.cancelContinuousSwipe() } just runs
        view.reset()
        verify(exactly = 1) { overlay.clear() }
        view.clearSwipeState()
        verify(exactly = 2) { overlay.clear() }
    }

    private fun Any.setField(name: String, value: Any?) {
        var cls: Class<*>? = javaClass
        while (cls != null) {
            val field = cls.declaredFields.firstOrNull { it.name == name }
            if (field != null) {
                field.isAccessible = true
                field.set(this, value)
                return
            }
            cls = cls.superclass
        }
        throw AssertionError("field $name not found on ${javaClass.name}")
    }
}
