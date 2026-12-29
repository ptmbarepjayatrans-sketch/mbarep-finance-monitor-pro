package id.biz.mitraabadi.trader

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Native animated Mitra Abadi identity; no remote images or network dependency. */
class PremiumLogoView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var phase = 0f
    private val motion = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 3600L
        repeatCount = ValueAnimator.INFINITE
        interpolator = AccelerateDecelerateInterpolator()
        addUpdateListener { phase = it.animatedValue as Float; invalidate() }
    }

    init { setLayerType(LAYER_TYPE_SOFTWARE, null); motion.start() }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val side = min(width, height).toFloat()
        if (side <= 0f) return
        val save = canvas.save()
        canvas.translate(width / 2f, height / 2f)
        canvas.scale(side / 128f, side / 128f)

        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(0f, 0f, 62f,
            intArrayOf(Color.rgb(22, 68, 125), Color.rgb(7, 24, 49), Color.rgb(3, 10, 24)),
            floatArrayOf(0f, .66f, 1f), Shader.TileMode.CLAMP)
        canvas.drawCircle(0f, 0f, 61f, paint)
        paint.shader = null

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4f
        paint.shader = LinearGradient(-52f, -50f, 50f, 54f,
            intArrayOf(Color.rgb(255, 231, 151), Color.rgb(196, 130, 35), Color.rgb(255, 215, 102)),
            null, Shader.TileMode.CLAMP)
        canvas.drawCircle(0f, 0f, 56f, paint)
        paint.shader = null
        paint.strokeWidth = 1.2f
        paint.color = Color.argb(130, 74, 176, 255)
        canvas.drawCircle(0f, 0f, 49f, paint)

        paint.style = Paint.Style.FILL
        paint.shader = LinearGradient(0f, -48f, 0f, -22f,
            intArrayOf(Color.rgb(255, 238, 165), Color.rgb(190, 119, 26)), null, Shader.TileMode.CLAMP)
        val crown = Path().apply {
            moveTo(-30f, -38f); lineTo(-27f, -53f); lineTo(-14f, -43f)
            lineTo(0f, -58f); lineTo(14f, -43f); lineTo(27f, -53f)
            lineTo(30f, -38f); close()
        }
        canvas.drawPath(crown, paint)
        paint.shader = null

        val bars = floatArrayOf(-34f, -24f, -14f, -4f, 7f, 18f, 29f)
        val heights = floatArrayOf(12f, 19f, 14f, 29f, 35f, 25f, 42f)
        for (i in bars.indices) {
            val up = i % 2 == 0
            paint.color = if (up) Color.rgb(33, 218, 157) else Color.rgb(247, 89, 105)
            paint.strokeWidth = 2f
            canvas.drawLine(bars[i], 38f, bars[i], 38f - heights[i] - 5f, paint)
            canvas.drawRoundRect(RectF(bars[i] - 3f, 38f - heights[i], bars[i] + 3f, 38f), 1.5f, 1.5f, paint)
        }

        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
        paint.textSize = 51f
        paint.shader = LinearGradient(-24f, -18f, 30f, 20f,
            intArrayOf(Color.WHITE, Color.rgb(206, 220, 238), Color.rgb(255, 202, 76)),
            null, Shader.TileMode.CLAMP)
        paint.setShadowLayer(5f, 0f, 2f, Color.rgb(0, 0, 0))
        canvas.drawText("MA", 0f, 18f, paint)
        paint.clearShadowLayer()
        paint.shader = null

        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        paint.strokeWidth = 5f
        paint.shader = LinearGradient(-40f, 30f, 38f, -28f,
            intArrayOf(Color.rgb(255, 236, 158), Color.rgb(219, 151, 37)), null, Shader.TileMode.CLAMP)
        val arrow = Path().apply {
            moveTo(-39f, 29f); cubicTo(-19f, 10f, 1f, 6f, 28f, -24f)
            moveTo(12f, -24f); lineTo(29f, -25f); lineTo(28f, -8f)
        }
        canvas.drawPath(arrow, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.6f
        paint.color = Color.argb((95 + 90 * (0.5 + 0.5 * sin(phase * 2.0 * PI))).toInt(), 90, 196, 255)
        canvas.drawArc(RectF(-45f, -45f, 45f, 45f), phase * 360f, 86f, false, paint)
        paint.style = Paint.Style.FILL
        val sparkleX = (cos(phase * 2.0 * PI) * 45.0).toFloat()
        val sparkleY = (sin(phase * 2.0 * PI) * 45.0).toFloat()
        paint.color = Color.WHITE
        paint.setShadowLayer(8f, 0f, 0f, Color.rgb(74, 184, 255))
        canvas.drawCircle(sparkleX, sparkleY, 2.5f, paint)
        paint.clearShadowLayer()

        canvas.restoreToCount(save)
    }

    override fun onDetachedFromWindow() { motion.cancel(); super.onDetachedFromWindow() }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (!motion.isStarted) motion.start() }
}

/** Animated live-intelligence banner, decorative only; market values remain API-sourced. */
class PremiumPulseBanner(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var phase = 0f
    private val motion = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 2800L
        repeatCount = ValueAnimator.INFINITE
        interpolator = AccelerateDecelerateInterpolator()
        addUpdateListener { phase = it.animatedValue as Float; invalidate() }
    }

    init { motion.start() }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val rect = RectF(0f, 0f, w, h)
        paint.style = Paint.Style.FILL
        paint.shader = LinearGradient(0f, 0f, w, h,
            intArrayOf(Color.rgb(16, 39, 69), Color.rgb(6, 18, 36), Color.rgb(17, 34, 56)),
            null, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(rect, 18f, 18f, paint)
        paint.shader = null

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.3f
        paint.color = Color.argb((90 + 95 * (0.5 + 0.5 * sin(phase * 2.0 * PI))).toInt(), 221, 173, 72)
        canvas.drawRoundRect(RectF(1f, 1f, w - 1f, h - 1f), 18f, 18f, paint)

        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.LEFT
        paint.typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
        paint.textSize = 11.5f
        paint.color = Color.rgb(255, 222, 139)
        canvas.drawText("REAL-TIME TRADING INTELLIGENCE", 15f, h * .43f, paint)
        paint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        paint.textSize = 9.2f
        paint.color = Color.rgb(166, 194, 224)
        canvas.drawText("MT5  •  VPS  •  MULTI-TIMEFRAME  •  CLOUD AI", 15f, h * .70f, paint)

        val cx = w - 31f
        val cy = h / 2f
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.4f
        for (i in 0..2) {
            val radius = 7f + i * 7f + (phase * 5f)
            paint.color = Color.argb((155 - i * 40).coerceIn(35, 155), 62, 185, 255)
            canvas.drawCircle(cx, cy, radius, paint)
        }
        paint.style = Paint.Style.FILL
        paint.color = Color.rgb(57, 221, 165)
        paint.setShadowLayer(7f, 0f, 0f, Color.rgb(57, 221, 165))
        canvas.drawCircle(cx, cy, 4f, paint)
        paint.clearShadowLayer()
    }

    override fun onDetachedFromWindow() { motion.cancel(); super.onDetachedFromWindow() }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (!motion.isStarted) motion.start() }
}
