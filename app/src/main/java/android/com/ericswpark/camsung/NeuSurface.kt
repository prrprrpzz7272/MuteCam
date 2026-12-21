package android.com.ericswpark.camsung

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.widget.FrameLayout
import androidx.core.content.ContextCompat
import androidx.core.content.withStyledAttributes
import androidx.core.graphics.ColorUtils

/**
 * A neumorphic container: a raised rounded surface with a soft dark shadow (bottom-right) and a
 * light one (top-left). Used for cards and pill buttons. When clickable, it sinks in while pressed.
 *
 * The shadows are drawn inside the view's own bounds (the surface is inset by `neuShadowPadding`
 * and that inset is added to the padding), so parents don't need clipChildren="false".
 */
class NeuSurface @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : FrameLayout(context, attrs, defStyleAttr) {

    private val dp = resources.displayMetrics.density
    private var radius = 20 * dp
    private var shadowPad = 14 * dp

    private val bg = ContextCompat.getColor(context, R.color.neu_bg)
    private val shadowDark = ContextCompat.getColor(context, R.color.neu_shadow_dark)
    private val shadowLight = ContextCompat.getColor(context, R.color.neu_shadow_light)

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bg }
    private val facePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var faceRaised: Shader? = null
    private var facePressed: Shader? = null

    init {
        context.withStyledAttributes(attrs, R.styleable.NeuSurface) {
            radius = getDimension(R.styleable.NeuSurface_neuCornerRadius, radius)
            shadowPad = getDimension(R.styleable.NeuSurface_neuShadowPadding, shadowPad)
        }
        setWillNotDraw(false)
        setLayerType(LAYER_TYPE_SOFTWARE, null)
        val p = shadowPad.toInt()
        setPadding(paddingLeft + p, paddingTop + p, paddingRight + p, paddingBottom + p)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val l = shadowPad
        val t = shadowPad
        val r = w - shadowPad
        val b = h - shadowPad
        val light = ColorUtils.blendARGB(bg, Color.WHITE, 0.3f)
        val dark = ColorUtils.blendARGB(bg, Color.BLACK, 0.04f)
        faceRaised = LinearGradient(l, t, r, b, light, dark, Shader.TileMode.CLAMP)
        facePressed = LinearGradient(l, t, r, b, dark, light, Shader.TileMode.CLAMP)
    }

    override fun drawableStateChanged() {
        super.drawableStateChanged()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        rect.set(shadowPad, shadowPad, width - shadowPad, height - shadowPad)
        val r = minOf(radius, rect.height() / 2f)
        val pressed = isPressed
        val d = (if (pressed) 2f else 5f) * dp
        val blur = (if (pressed) 5f else 12f) * dp

        shadowPaint.setShadowLayer(blur, d, d, shadowDark)
        canvas.drawRoundRect(rect, r, r, shadowPaint)
        shadowPaint.setShadowLayer(blur, -d, -d, shadowLight)
        canvas.drawRoundRect(rect, r, r, shadowPaint)
        shadowPaint.clearShadowLayer()

        facePaint.shader = if (pressed) facePressed else faceRaised
        canvas.drawRoundRect(rect, r, r, facePaint)
        super.onDraw(canvas)
    }
}
