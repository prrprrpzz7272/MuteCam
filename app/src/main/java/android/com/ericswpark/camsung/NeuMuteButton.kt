package android.com.ericswpark.camsung

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import kotlin.math.min

/**
 * The big neumorphic toggle on the main screen.
 *
 * Off: a raised, neutral grey disc. On: the centre sinks in and a red ring, icon and label glow.
 * Everything is drawn here (soft shadows and glows need BlurMaskFilter / shadow layers, so the
 * view uses a software layer; it is a single view, so that is cheap).
 */
class NeuMuteButton @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private val dp = resources.displayMetrics.density
    private fun color(id: Int) = ContextCompat.getColor(context, id)

    private val bg = color(R.color.neu_bg)
    private val shadowDark = color(R.color.neu_shadow_dark)
    private val shadowLight = color(R.color.neu_shadow_light)
    private val accent = color(R.color.neu_accent)
    private val offColor = color(R.color.neu_off)
    private val track = color(R.color.neu_track)

    /** 0 = off, 1 = on; animated between the two. */
    private var progress = 0f
    private var animator: ValueAnimator? = null
    private var label = ""

    private val iconOn: Drawable = ContextCompat.getDrawable(context, R.drawable.ic_tile_camera_muted)!!.mutate()
    private val iconOff: Drawable = ContextCompat.getDrawable(context, R.drawable.ic_tile_camera)!!.mutate()
    private var iconOnAlpha: Bitmap? = null
    private var iconOffAlpha: Bitmap? = null
    private var iconSize = 0

    // Geometry and gradients, computed once per size (not in onDraw).
    private var cx = 0f
    private var cy = 0f
    private var r = 0f
    private var baseShader: Shader? = null
    private var innerConvex: Shader? = null
    private var innerConcave: Shader? = null

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bg }
    private val facePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        maskFilter = BlurMaskFilter(16 * dp, BlurMaskFilter.Blur.NORMAL)
    }
    private val iconGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        maskFilter = BlurMaskFilter(12 * dp, BlurMaskFilter.Blur.NORMAL)
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 18f, resources.displayMetrics)
        letterSpacing = 0.02f
    }

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
        isClickable = true
        isFocusable = true
    }

    /** Updates the state; animates the glow unless [animate] is false (first layout). */
    fun setState(muted: Boolean, label: String, animate: Boolean) {
        this.label = label
        val target = if (muted) 1f else 0f
        animator?.cancel()
        if (!animate || progress == target) {
            progress = target
            invalidate()
            return
        }
        animator = ValueAnimator.ofFloat(progress, target).apply {
            duration = 320
            interpolator = DecelerateInterpolator()
            addUpdateListener { progress = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // Always square.
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        val s = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED) w else min(w, h)
        setMeasuredDimension(s, s)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        iconSize = (min(w, h) * 0.17f).toInt().coerceAtLeast(1)
        iconOnAlpha = alphaOf(iconOn, iconSize)
        iconOffAlpha = alphaOf(iconOff, iconSize)

        cx = w / 2f
        cy = h / 2f
        r = min(w, h) / 2f - 28 * dp
        baseShader = LinearGradient(
            cx - r, cy - r, cx + r, cy + r,
            ColorUtils.blendARGB(bg, Color.WHITE, 0.35f), ColorUtils.blendARGB(bg, Color.BLACK, 0.04f),
            Shader.TileMode.CLAMP,
        )
        val innerR = r * INNER
        val light = ColorUtils.blendARGB(bg, Color.WHITE, 0.55f)
        val dark = ColorUtils.blendARGB(bg, Color.BLACK, 0.07f)
        innerConvex = LinearGradient(cx - innerR, cy - innerR, cx + innerR, cy + innerR, light, dark, Shader.TileMode.CLAMP)
        innerConcave = LinearGradient(cx - innerR, cy - innerR, cx + innerR, cy + innerR, dark, light, Shader.TileMode.CLAMP)
    }

    private fun alphaOf(d: Drawable, size: Int): Bitmap {
        val bmp = createBitmap(size, size)
        d.setBounds(0, 0, size, size)
        d.setTint(Color.WHITE)
        d.draw(Canvas(bmp))
        return bmp.extractAlpha().also { bmp.recycle() }
    }

    override fun setPressed(pressed: Boolean) {
        super.setPressed(pressed)
        val s = if (pressed) 0.97f else 1f
        animate().scaleX(s).scaleY(s).setDuration(120).start()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val p = progress

        // 1. Raised base: dark shadow bottom-right, light shadow top-left.
        val d = 10 * dp
        shadowPaint.setShadowLayer(22 * dp, d, d, shadowDark)
        canvas.drawCircle(cx, cy, r, shadowPaint)
        shadowPaint.setShadowLayer(22 * dp, -d, -d, shadowLight)
        canvas.drawCircle(cx, cy, r, shadowPaint)
        shadowPaint.clearShadowLayer()
        facePaint.shader = baseShader
        canvas.drawCircle(cx, cy, r, facePaint)

        // 2. Ring groove, then the red ring and its glow fading in with p.
        val ringR = r * 0.84f
        val ringW = 9 * dp
        ringPaint.strokeWidth = ringW
        ringPaint.color = track
        canvas.drawCircle(cx, cy, ringR, ringPaint)
        if (p > 0f) {
            glowPaint.strokeWidth = ringW * 1.8f
            glowPaint.color = ColorUtils.setAlphaComponent(accent, (150 * p).toInt())
            canvas.drawCircle(cx, cy, ringR, glowPaint)
            ringPaint.color = ColorUtils.setAlphaComponent(accent, (255 * p).toInt())
            canvas.drawCircle(cx, cy, ringR, ringPaint)
        }

        // 3. Centre disc: convex when off, concave (pressed in) when on.
        val innerR = r * INNER
        facePaint.shader = innerConvex
        facePaint.alpha = (255 * (1f - p)).toInt()
        canvas.drawCircle(cx, cy, innerR, facePaint)
        facePaint.shader = innerConcave
        facePaint.alpha = (255 * p).toInt()
        canvas.drawCircle(cx, cy, innerR, facePaint)
        facePaint.alpha = 255

        // 4. Icon (with a soft glow when on) and the short status label.
        val content = ColorUtils.blendARGB(offColor, accent, p)
        val iconTop = cy - iconSize * 0.95f
        val iconLeft = cx - iconSize / 2f
        val icon = if (p >= 0.5f) iconOn else iconOff
        val alpha = if (p >= 0.5f) iconOnAlpha else iconOffAlpha
        if (p > 0f && alpha != null) {
            iconGlowPaint.color = ColorUtils.setAlphaComponent(accent, (200 * p).toInt())
            canvas.drawBitmap(alpha, iconLeft, iconTop, iconGlowPaint)
        }
        icon.setBounds(iconLeft.toInt(), iconTop.toInt(), (iconLeft + iconSize).toInt(), (iconTop + iconSize).toInt())
        icon.setTint(content)
        icon.draw(canvas)

        textPaint.color = content
        if (p > 0f) {
            textPaint.setShadowLayer(10 * dp, 0f, 0f, ColorUtils.setAlphaComponent(accent, (170 * p).toInt()))
        } else {
            textPaint.clearShadowLayer()
        }
        canvas.drawText(label, cx, cy + iconSize * 0.75f, textPaint)
    }

    private companion object {
        /** Centre disc radius as a fraction of the button radius. */
        const val INNER = 0.68f
    }
}
