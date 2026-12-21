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
import androidx.core.graphics.withScale
import kotlin.math.min

/**
 * The big round mute toggle on the main screen. The ring plays the part of the "sound-proof
 * bubble" from the app icon.
 *
 * Off: neutral grey ring, card-coloured disc, grey camera with sound waves.
 * On: the ring turns to the palette accent (colorPrimary, animated 220 ms), the disc gets a faint
 * accent tint and the camera rests on a cloud cushion. The two icons cross-fade with a slight
 * scale. Touch feedback: a ripple clipped to the circle plus a small press scale.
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
    /** One UI palette colour (system accent on Android 12+, One UI blue before). */
    private val accent = color(R.color.mc_accent)

    private val ringWidth = 7 * dp
    private val iconSize = (72 * dp).toInt()

    /** 0 = off, 1 = on; animated between the two. */
    private var progress = 0f
    private var animator: ValueAnimator? = null

    private val iconOn: Drawable = ContextCompat.getDrawable(context, R.drawable.ic_mute_camera_on)!!.mutate()
    private val iconOff: Drawable = ContextCompat.getDrawable(context, R.drawable.ic_mute_camera_off)!!.mutate()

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
        iconOn.setTint(accent)
        iconOff.setTint(iconOffColor)
    }

    /** Shows the state; animates ring, tint and icons unless [animate] is false (first layout). */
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
        val l = cx.toInt() - iconSize / 2
        val t = cy.toInt() - iconSize / 2
        iconOn.setBounds(l, t, l + iconSize, t + iconSize)
        iconOff.setBounds(l, t, l + iconSize, t + iconSize)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val p = progress
        val r = radius - ringWidth / 2f

        // Disc: card colour with a faint accent tint when on (10 %).
        discPaint.color = ColorUtils.blendARGB(cardColor, accent, 0.10f * p)
        canvas.drawCircle(cx, cy, r, discPaint)

        // Ring: neutral grey to the palette accent.
        ringPaint.color = ColorUtils.blendARGB(ringOff, accent, p)
        canvas.drawCircle(cx, cy, r, ringPaint)

        // Icons cross-fade; the incoming one grows from 90 % to 100 %.
        if (p < 1f) {
            iconOff.alpha = ((1f - p) * 255).toInt()
            val s = 1f - 0.1f * p
            canvas.withScale(s, s, cx, cy) { iconOff.draw(this) }
        }
        if (p > 0f) {
            iconOn.alpha = (p * 255).toInt()
            val s = 0.9f + 0.1f * p
            canvas.withScale(s, s, cx, cy) { iconOn.draw(this) }
        }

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
