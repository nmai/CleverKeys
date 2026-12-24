package tribixbite.cleverkeys.theme

/**
 * Which key-press previews are on screen, and until when: one per finger that is down, plus the
 * ones of keys just typed, which stay [lingerMs] after the release so a quick tap is seen at all.
 *
 * A preview is never open-ended. A held one goes with its finger's release or [clear]; a released
 * one has a fixed end that [visible] enforces by itself, so a late timer cannot leave it drawn, and
 * [dropHeld] removes one whose release never arrived (maintainer 2026-10-30: a lost release had
 * left a preview on screen).
 *
 * Pure JVM (`KeyPreviewsTest`); `KeyPreviewOverlay` draws what this says. Times are on one
 * monotonic clock, in ms.
 *
 * @param T what is drawn.
 */
class KeyPreviews<T>(private val lingerMs: Long = LookPreviewPolicy.LINGER_MS) {

    /** [hideAtMs] null = its finger is still down. */
    private class Shown<T>(val pointerId: Int, val key: Any, val preview: T, var hideAtMs: Long? = null)

    /** In press order: the latest is drawn last, on top. */
    private val shown = ArrayList<Shown<T>>()

    /** Finger [pointerId] pressed [key]. The same key's earlier preview is replaced, not doubled. */
    fun press(pointerId: Int, key: Any, preview: T) {
        shown.removeAll { it.key == key || (it.pointerId == pointerId && it.hideAtMs == null) }
        shown.add(Shown(pointerId, key, preview))
    }

    /**
     * Finger [pointerId] lifted. Its preview lingers when [typed] says the release typed what the
     * preview shows; after anything else (a corner swipe, a word swipe, a cancelled press) it goes
     * at once, so it never names a character that was not typed.
     */
    fun release(pointerId: Int, nowMs: Long, typed: (T) -> Boolean) {
        val held = shown.firstOrNull { it.pointerId == pointerId && it.hideAtMs == null } ?: return
        if (typed(held.preview)) held.hideAtMs = nowMs + lingerMs else shown.remove(held)
    }

    /** Drops previews still waiting for a release. True if there were any. */
    fun dropHeld(): Boolean = shown.removeAll { it.hideAtMs == null }

    /** Drops every preview. True if there were any. */
    fun clear(): Boolean {
        if (shown.isEmpty()) return false
        shown.clear()
        return true
    }

    /** What to draw at [nowMs], in drawing order. */
    fun visible(nowMs: Long): List<T> {
        dropEnded(nowMs)
        return shown.map { it.preview }
    }

    /**
     * How long until the next lingering preview ends, or null when none lingers. Never 0: one that
     * has ended is dropped here too, or a timer set from this would fire again and again until
     * something was drawn.
     */
    fun nextHideInMs(nowMs: Long): Long? {
        dropEnded(nowMs)
        return shown.mapNotNull { it.hideAtMs }.minOrNull()?.let { it - nowMs }
    }

    private fun dropEnded(nowMs: Long) {
        shown.removeAll { s -> s.hideAtMs.let { it != null && it <= nowMs } }
    }
}
