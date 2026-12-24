package tribixbite.cleverkeys

import android.os.Handler
import android.util.Log
import android.util.Xml
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.runs
import io.mockk.spyk
import io.mockk.unmockkAll
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.kxml2.io.KXmlParser
import org.objenesis.ObjenesisStd
import tribixbite.cleverkeys.autocorrect.LetterTap
import tribixbite.cleverkeys.customization.ShortSwipeCustomizationManager

/**
 * A key press, through the real [Pointers] release and the real [Keyboard2View], to the service that
 * hands its position to the typed word. The position must be there while the key acts and gone after.
 */
class LetterTapRouteTest {

    private val objenesis = ObjenesisStd()
    private val snap = testConfigSnapshot(short_gestures_enabled = true, swipe_typing_enabled = true, margin_left = 0f)
    private val config = mockk<Config>(relaxed = true)
    private val service = mockk<CleverKeysService>(relaxed = true)
    private lateinit var keyboard: KeyboardData
    private lateinit var view: Keyboard2View
    private lateinit var pointers: Pointers
    private lateinit var ptrs: ArrayList<Pointers.Pointer>

    /** What happened in order: the taps the service was offered and the keys that acted. */
    private val events = ArrayList<Any?>()

    @Before
    fun setUp() {
        mockkStatic(Log::class, Xml::class)
        every { Log.d(any(), any<String>()) } returns 0
        every { Log.i(any(), any<String>()) } returns 0
        every { Log.w(any(), any<String>()) } returns 0
        every { Log.e(any(), any<String>()) } returns 0
        every { Xml.newPullParser() } answers { KXmlParser() }

        keyboard = KeyboardData.load_string_exn(
            "<keyboard bottom_row=\"false\"><row><key key0=\"a\"/><key key0=\"s\" key2=\"a\"/><key key0=\"space\"/></row></keyboard>"
        )
        every { config.snapshot } returns snap
        val keyHandler = mockk<Config.IKeyEventHandler>(relaxed = true)
        every { keyHandler.key_up(any(), any(), any()) } answers { events += firstArg<KeyValue?>(); Unit }
        config.setField("handler", keyHandler)
        every { service.offerLetterTap(any()) } answers { events += firstArg<LetterTap?>()?.letter ?: "end"; Unit }

        view = spyk(objenesis.newInstance(Keyboard2View::class.java))
        every { view.invalidate() } just runs
        every { view.onPointerFlagsChanged(any()) } just runs
        view.setField("_keyboard", keyboard)
        view.setField("_keyWidth", 100f)
        view.setField("_tc", objenesis.newInstance(Theme.Computed::class.java).apply { setField("row_height", 150f) })
        view.setField("_config", config)
        view.setField("_keyboard2", service)

        ptrs = ArrayList()
        pointers = objenesis.newInstance(Pointers::class.java)
        pointers.setField("_ptrs", ptrs)
        pointers.setField("_config", config)
        pointers.setField("_handler", view)
        pointers.setField("_longpress_handler", mockk<Handler>(relaxed = true))
        pointers.setField("_swipeRecognizer", mockk<EnhancedSwipeGestureRecognizer>(relaxed = true))
        pointers.setField("_gestureClassifier", GestureClassifier())
        pointers.setField("_customSwipeManager", mockk<ShortSwipeCustomizationManager>(relaxed = true).also {
            every { it.getMapping(any(), any()) } returns null
        })
        view.setField("_pointers", pointers)
    }

    @After
    fun tearDown() = unmockkAll()

    private fun press(column: Int, x: Float, id: Int = 0, value: KeyValue? = keyboard.rows[0].keys[column].keys[0]) {
        val key = keyboard.rows[0].keys[column]
        ptrs.add(Pointers.Pointer(id, key, value, x, 75f, Pointers.Modifiers.EMPTY, 0, snap))
        pointers.onTouchUp(id, x, 75f)
    }

    private val a = KeyValue.makeCharKey('a')

    @Test
    fun aLetterTapIsOfferedWhileItsKeyActsAndWithdrawnAfter() {
        press(0, 50f)
        assertThat(events).containsExactly('a', a, "end").inOrder()
    }

    @Test
    fun aCapitalIsStillTheTapOfItsKey() {
        press(0, 50f, value = KeyValue.makeCharKey('A'))
        assertThat(events).containsExactly('a', KeyValue.makeCharKey('A'), "end").inOrder()
    }

    @Test
    fun theOfferIsWhereTheFingerWentDown() {
        val offered = ArrayList<LetterTap?>()
        every { service.offerLetterTap(any()) } answers { offered += firstArg<LetterTap?>(); Unit }
        press(0, 98f)
        assertWithMessage("two pixels from S").that(offered.first()!!.excess('s')).isWithin(1e-3f).of(0.04f)
    }

    @Test
    fun aKeyThatIsNoLetterOffersNothing() {
        press(2, 250f)
        assertThat(events).containsExactly(KeyValue.getKeyByName("space"))
    }

    @Test
    fun aLetterFromASubkeyOffersNothingEvenIfItHasAKeyOfItsOwn() {
        press(1, 150f, value = a)
        assertThat(events).containsExactly(a)
    }

    @Test
    fun anAccessibilityClickOffersNothing() {
        press(0, 50f, id = Pointers.ACCESSIBILITY_POINTER_ID)
        assertThat(events).containsExactly(a)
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
