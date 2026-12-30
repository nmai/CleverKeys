package tribixbite.cleverkeys

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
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
 * Every finger has its own preview, from its press to its release: one never outlives the press
 * (maintainer 2026-10-30), whichever way the press ends.
 */
internal class KeyPreviewOverlay(private val view: View) {

    /** One preview, resolved at the press; [frame] is in [view]'s pixels. */
    class Item(
        val label: String,
        val frame: LookPreviewFrame,
        val fill: Int,
        /** Offset of the soft shadow; 0 = none. */
        val shadowDy: Float,
        /** Asked for at each draw: the theme sets up one shared paint per label. */
        val labelPaint: () -> Paint,
    )

    /** By pointer id, in press order: the latest is drawn last, on top. */
    private val previews = LinkedHashMap<Int, Item>()

    /** Where [layer] is added now: the parent, or [view] itself when it has none to draw in. */
    private var host: View? = null

    /** How far above [view]'s top edge a preview may reach, in px. */
    val roomAbove: Float
        get() = if (view.parent is ViewGroup) view.top.coerceAtLeast(0).toFloat() else 0f

    fun show(pointerId: Int, item: Item) {
        attach()
        previews.remove(pointerId)
        previews[pointerId] = item
        layer.invalidateSelf()
    }

    /** Finger [pointerId] lifted. */
    fun release(pointerId: Int) {
        if (previews.remove(pointerId) != null) layer.invalidateSelf()
    }

    /** Ends every preview. Cheap when there is none (called for every sample of a swipe). */
    fun clear() {
        if (previews.isEmpty()) return
        previews.clear()
        layer.invalidateSelf()
    }

    /** Ends every preview and leaves the parent's overlay ([view] is being detached). */
    fun detach() {
        previews.clear()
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

    private val layer = object : Drawable() {
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SHADOW_COLOR }
        private val rect = RectF()

        override fun draw(canvas: Canvas) {
            if (previews.isEmpty()) return
            val saved = canvas.save()
            if (host !== view) canvas.translate(view.left.toFloat(), view.top.toFloat())
            for (item in previews.values) drawPreview(canvas, item)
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
            // A string key's whole text is its label: it stays inside the bubble.
            p.textSize = SubLabelSizing.fitToWidth(p.textSize, p.measureText(item.label), (f.headRight - f.headLeft) * 0.9f)
            canvas.drawText(item.label, f.labelCenterX, f.labelCenterY - (p.ascent() + p.descent()) / 2f, p)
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
