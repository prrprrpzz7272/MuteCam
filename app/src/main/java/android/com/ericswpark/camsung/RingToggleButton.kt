package android.com.ericswpark.camsung

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.ShapeDrawable
import android.graphics.drawable.shapes.OvalShape
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import kotlin.math.min

/**
 * The big round mute toggle on the main screen.
 *
 * Off: neutral grey ring, card-coloured disc, grey camera icon.
 * On: the ring turns red (animated, 220 ms), the disc gets a faint red tint and the icon becomes
 * the red "muted camera". Touch feedback is a ripple clipped to the circle plus a slight press scale.
 * All colours come from resources, so light and dark mode follow values / values-night.
 */
class RingToggleButton @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private val dp = resources.displayMetrics.density
    private fun color(id: Int) = ContextCompat.getColor(context, id)

    private val cardColor = color(R.color.mc_card)
    private val ringOff = color(R.color.mc_ring_off)
    private val iconOffColor = color(R.color.mc_text_secondary)
    private val red = color(R.color.mc_mute_red)

    private val ringWidth = 7 * dp

    /** 0 = off, 1 = on; animated between the two. */
    private var progress = 0f
    private var animator: ValueAnimator? = null

    private val iconOn: Drawable = ContextCompat.getDrawable(context, R.drawable.ic_tile_camera_muted)!!.mutate()
    private val iconOff: Drawable = ContextCompat.getDrawable(context, R.drawable.ic_tile_camera)!!.mutate()

    private val discPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = ringWidth
    }

    private val ripple = RippleDrawable(
        ColorStateList.valueOf(ColorUtils.setAlphaComponent(color(R.color.mc_text_primary), 0x1F)),
        null,
        ShapeDrawable(OvalShape()),
    ).also { it.callback = this }

    private var cx = 0f
    private var cy = 0f
    private var radius = 0f

    init {
        isClickable = true
        isFocusable = true
    }

    /** Shows the state; animates the ring unless [animate] is false (first layout). */
    fun setMuted(muted: Boolean, animate: Boolean) {
        val target = if (muted) 1f else 0f
        animator?.cancel()
        if (!animate || progress == target) {
            progress = target
            invalidate()
            return
        }
        animator = ValueAnimator.ofFloat(progress, target).apply {
            duration = 220
            interpolator = DecelerateInterpolator()
            addUpdateListener { progress = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        cx = w / 2f
        cy = h / 2f
        radius = min(w, h) / 2f
        val r = radius.toInt()
        ripple.setBounds(cx.toInt() - r, cy.toInt() - r, cx.toInt() + r, cy.toInt() + r)
        val icon = (radius * 0.62f).toInt()
        val l = cx.toInt() - icon / 2
        val t = cy.toInt() - icon / 2
        iconOn.setBounds(l, t, l + icon, t + icon)
        iconOff.setBounds(l, t, l + icon, t + icon)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val p = progress

        // Disc: card colour with a faint red tint when on (8 %).
        discPaint.color = ColorUtils.blendARGB(cardColor, red, 0.08f * p)
        canvas.drawCircle(cx, cy, radius - ringWidth / 2f, discPaint)

        // Ring, inside the bounds so the stroke is never clipped.
        ringPaint.color = ColorUtils.blendARGB(ringOff, red, p)
        canvas.drawCircle(cx, cy, radius - ringWidth / 2f, ringPaint)

        val icon = if (p >= 0.5f) iconOn else iconOff
        icon.setTint(ColorUtils.blendARGB(iconOffColor, red, p))
        icon.draw(canvas)

        ripple.draw(canvas)
    }

    override fun setPressed(pressed: Boolean) {
        super.setPressed(pressed)
        val s = if (pressed) 0.96f else 1f
        animate().scaleX(s).scaleY(s).setDuration(120).start()
    }

    override fun drawableStateChanged() {
        super.drawableStateChanged()
        if (ripple.isStateful && ripple.setState(drawableState)) invalidate()
    }

    override fun drawableHotspotChanged(x: Float, y: Float) {
        super.drawableHotspotChanged(x, y)
        ripple.setHotspot(x, y)
    }

    override fun verifyDrawable(who: Drawable): Boolean = who === ripple || super.verifyDrawable(who)

    override fun jumpDrawablesToCurrentState() {
        super.jumpDrawablesToCurrentState()
        ripple.jumpToCurrentState()
    }
}
