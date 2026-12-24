package tribixbite.cleverkeys

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import tribixbite.cleverkeys.theme.KeyPreviews
import tribixbite.cleverkeys.theme.LookPreviewFrame

/**
 * Draws a look's key-press previews for [view] (the keyboard) in the overlay of its PARENT, the
 * column that also holds the suggestion strip. A view cannot draw above its own top edge, so
 * while the previews were part of the keyboard's own drawing a top-row one was pushed down onto
 * its key, under the finger. From the parent's overlay it rises over the strip, as Gboard's does.
 * The IME window's top edge is still the limit ([roomAbove]).
 *
 * Showing or ending a preview redraws only this overlay, not the keys. The overlay takes no
 * touches: a tap on the strip under a preview reaches the strip.
 *
 * How long a preview stays is [KeyPreviews]' business.
 */
internal class KeyPreviewOverlay(private val view: View) {

    /** One preview, resolved at the press: [value] is what the key types, [frame] is in [view]'s pixels. */
    class Item(
        val value: KeyValue,
        val frame: LookPreviewFrame,
        val fill: Int,
        /** Offset of the soft shadow; 0 = none. */
        val shadowDy: Float,
        /** Asked for at each draw: the theme sets up one shared paint per label. */
        val labelPaint: () -> Paint,
    )

    private val previews = KeyPreviews<Item>()

    /** Where [layer] is added now: the parent, or [view] itself when it has none to draw in. */
    private var host: View? = null

    private val refreshWhenDue = Runnable { refresh() }

    /** How far above [view]'s top edge a preview may reach, in px. */
    val roomAbove: Float
        get() = if (view.parent is ViewGroup) view.top.coerceAtLeast(0).toFloat() else 0f

    fun show(pointerId: Int, key: KeyboardData.Key, item: Item) {
        attach()
        previews.press(pointerId, key, item)
        refresh()
    }

    /** [pointerId] lifted, having typed [typed] (null = nothing). */
    fun release(pointerId: Int, typed: KeyValue?) {
        previews.release(pointerId, now()) { it.value == typed }
        refresh()
    }

    /** A first finger is going down, so nothing else can still be held. */
    fun dropHeld() {
        if (previews.dropHeld()) refresh()
    }

    /** Ends every preview now. Cheap when there is none (called for every sample of a swipe). */
    fun clear() {
        if (previews.clear()) refresh()
    }

    /** Ends every preview and leaves the parent's overlay ([view] is being detached). */
    fun detach() {
        previews.clear()
        view.removeCallbacks(refreshWhenDue)
        host?.overlay?.remove(layer)
        host = null
    }

    private fun attach() {
        val parent = view.parent as? ViewGroup ?: view
        if (host !== parent) {
            host?.overlay?.remove(layer)
            parent.overlay.add(layer)
            host = parent
        }
        layer.setBounds(0, 0, parent.width, parent.height)
    }

    private fun refresh() {
        layer.invalidateSelf()
        view.removeCallbacks(refreshWhenDue)
        previews.nextHideInMs(now())?.let { view.postDelayed(refreshWhenDue, it) }
    }

    private fun now(): Long = SystemClock.uptimeMillis()

    private val layer = object : Drawable() {
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SHADOW_COLOR }
        private val rect = RectF()

        override fun draw(canvas: Canvas) {
            val items = previews.visible(now())
            if (items.isEmpty()) return
            val saved = canvas.save()
            if (host !== view) canvas.translate(view.left.toFloat(), view.top.toFloat())
            for (item in items) drawPreview(canvas, item)
            canvas.restoreToCount(saved)
        }

        private fun drawPreview(canvas: Canvas, item: Item) {
            val f = item.frame
            if (item.shadowDy > 0f) {
                rect.set(f.headLeft, f.headTop + item.shadowDy, f.headRight, f.headBottom + item.shadowDy)
                canvas.drawRoundRect(rect, f.headRadius, f.headRadius, shadowPaint)
            }
            fillPaint.color = item.fill
            if (f.hasNeck) {
                rect.set(f.neckLeft, f.neckTop, f.neckRight, f.neckBottom)
                canvas.drawRoundRect(rect, f.neckRadius, f.neckRadius, fillPaint)
            }
            rect.set(f.headLeft, f.headTop, f.headRight, f.headBottom)
            canvas.drawRoundRect(rect, f.headRadius, f.headRadius, fillPaint)
            val p = item.labelPaint()
            canvas.drawText(item.value.getString(), f.labelCenterX, f.labelCenterY - (p.ascent() + p.descent()) / 2f, p)
        }

        override fun setAlpha(alpha: Int) = Unit
        override fun setColorFilter(colorFilter: ColorFilter?) = Unit

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    companion object {
        /** Gboard-style elevation: a soft offset shadow. */
        const val SHADOW_DY_DP = 1.5f
        private const val SHADOW_COLOR = 0x33000000
    }
}
