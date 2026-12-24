package tribixbite.cleverkeys.theme

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test

/** How long a look's key-press preview stays on screen ([KeyPreviews]). */
class KeyPreviewsTest {

    private val linger = 100L
    private val previews = KeyPreviews<String>(linger)

    private fun release(pointer: Int, typed: String?, now: Long) = previews.release(pointer, now) { it == typed }

    @Test
    fun aHeldKeysPreviewStaysAsLongAsTheFinger() {
        previews.press(0, "keyA", "a")
        assertThat(previews.visible(0)).containsExactly("a")
        assertThat(previews.visible(60_000)).containsExactly("a")
        assertWithMessage("nothing to time while it is held").that(previews.nextHideInMs(0)).isNull()
    }

    @Test
    fun aTypedKeysPreviewLingersAfterTheReleaseThenEndsByItself() {
        previews.press(0, "keyA", "a")
        release(0, "a", now = 1_000)
        assertThat(previews.nextHideInMs(1_000)).isEqualTo(linger)
        assertThat(previews.visible(1_000 + linger - 1)).containsExactly("a")
        assertWithMessage("gone at its end even if the timer that redraws is late")
            .that(previews.visible(1_000 + linger)).isEmpty()
        assertThat(previews.nextHideInMs(1_000 + linger)).isNull()
    }

    /** The overlay's timer asks this when it fires: 0 would make it fire again at once, until a draw. */
    @Test
    fun aPreviewThatHasEndedSetsNoTimer() {
        previews.press(0, "keyA", "a")
        release(0, "a", now = 1_000)
        assertThat(previews.nextHideInMs(1_000 + linger)).isNull()
        assertThat(previews.visible(1_000)).isEmpty()
    }

    @Test
    fun aReleaseThatTypedSomethingElseEndsThePreviewAtOnce() {
        for (typed in listOf("1", null)) { // a corner swipe; a word swipe or a cancelled press
            previews.press(0, "keyQ", "q")
            release(0, typed, now = 1_000)
            assertWithMessage("typed $typed").that(previews.visible(1_000)).isEmpty()
        }
    }

    @Test
    fun twoThumbsEachKeepTheirOwnPreview() {
        previews.press(0, "keyT", "t")
        previews.press(1, "keyH", "h")
        assertWithMessage("the latest press is drawn last, on top").that(previews.visible(0)).containsExactly("t", "h").inOrder()
        release(0, "t", now = 1_000)
        assertThat(previews.visible(1_000 + linger)).containsExactly("h")
        release(1, "h", now = 2_000)
        assertThat(previews.visible(2_000)).containsExactly("h")
        assertThat(previews.visible(2_000 + linger)).isEmpty()
    }

    @Test
    fun theSameKeyTypedAgainReplacesItsLingeringPreview() {
        previews.press(0, "keyL", "l")
        release(0, "l", now = 1_000)
        previews.press(0, "keyL", "l")
        assertWithMessage("one bubble, not two").that(previews.visible(1_050)).containsExactly("l")
        assertWithMessage("the first press's end does not take the second's preview")
            .that(previews.visible(1_000 + linger)).containsExactly("l")
    }

    @Test
    fun aFingersNextKeyLeavesThePreviousOneLingering() {
        previews.press(0, "keyA", "a")
        release(0, "a", now = 1_000)
        previews.press(0, "keyS", "s")
        assertThat(previews.visible(1_050)).containsExactly("a", "s").inOrder()
        release(0, "s", now = 1_060)
        assertThat(previews.nextHideInMs(1_060)).isEqualTo(linger - 60)
        assertThat(previews.visible(1_000 + linger)).containsExactly("s")
        assertThat(previews.visible(1_060 + linger)).isEmpty()
    }

    /** Maintainer 2026-10-30: a release that never arrived left a preview on screen. */
    @Test
    fun aLostReleaseCannotLeaveAPreviewBehind() {
        previews.press(0, "keyA", "a")
        assertThat(previews.dropHeld()).isTrue()
        assertThat(previews.visible(0)).isEmpty()

        previews.press(0, "keyA", "a")
        previews.press(0, "keyS", "s")
        assertWithMessage("a finger holds one key").that(previews.visible(0)).containsExactly("s")
        release(3, "s", now = 0)
        assertWithMessage("another finger's release is not this one's").that(previews.visible(60_000)).containsExactly("s")
    }

    @Test
    fun droppingHeldPreviewsKeepsTheLingeringOnes() {
        previews.press(0, "keyA", "a")
        release(0, "a", now = 1_000)
        assertThat(previews.dropHeld()).isFalse()
        assertThat(previews.visible(1_001)).containsExactly("a")
    }

    @Test
    fun clearEndsEverythingAndSaysWhetherThereWasAnything() {
        assertThat(previews.clear()).isFalse()
        previews.press(0, "keyA", "a")
        release(0, "a", now = 1_000)
        previews.press(1, "keyS", "s")
        assertThat(previews.clear()).isTrue()
        assertThat(previews.visible(1_001)).isEmpty()
        assertThat(previews.nextHideInMs(1_001)).isNull()
    }
}
