package tap.home.order

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import android.view.animation.LinearInterpolator

/**
 * The wait picture.
 * Making looks: one screen becomes three.
 * Building: an arrow drops onto a shelf inside the phone. That is a different action.
 * The caption sits centered under the phone.
 */
class WaitLook(context: Context) : View(context) {

    /** "Making three new looks" or "Building the app". Drawn under the phone. */
    var caption: String = ""
        set(value) {
            field = value
            invalidate()
        }

    /** True while the app is being assembled. False while new looks are drawn. */
    var building: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0xFFF2F2F2.toInt()
        strokeWidth = 2f * resources.displayMetrics.density
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFF2A2D33.toInt()
    }
    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFF0A0A0C.toInt()
    }
    private val mark = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFFF2F2F2.toInt()
    }
    private val arrow = Path()
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFF2F2F2.toInt()
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    private val body = RectF()
    private val card = RectF()
    private var phase = 0f

    // 0, 1, 2 screens, then it repeats. Linear so each step lasts the same time.
    private val anim = ValueAnimator.ofFloat(0f, 3f).apply {
        duration = 1800
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            phase = it.animatedValue as Float
            invalidate()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        anim.start()
    }

    override fun onDetachedFromWindow() {
        anim.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val density = resources.displayMetrics.density
        // Start large and shrink only if the words would run off the screen.
        var textSize = 28f * density
        textPaint.textSize = textSize
        val maxText = width - 48f * density
        if (caption.isNotEmpty()) {
            while (textPaint.measureText(caption) > maxText && textSize > 18f * density) {
                textSize -= density
                textPaint.textSize = textSize
            }
        }
        val textHeight = if (caption.isEmpty()) 0f else {
            val metrics = textPaint.fontMetrics
            metrics.descent - metrics.ascent
        }
        val captionGap = if (caption.isEmpty()) 0f else 24f * density
        val phoneW = (width * 0.46f).coerceAtMost(240f * density)
        val phoneH = phoneW * 1.75f
        val blockHeight = phoneH + captionGap + textHeight
        val left = (width - phoneW) / 2f
        val top = ((height - blockHeight) / 2f).coerceAtLeast(16f * density)
        body.set(left, top, left + phoneW, top + phoneH)
        val radius = 32f * density
        canvas.drawRoundRect(body, radius, radius, stroke)

        val pillW = 52f * density
        val pillH = 7f * density
        canvas.drawRoundRect(
            body.centerX() - pillW / 2f,
            body.top + 14f * density,
            body.centerX() + pillW / 2f,
            body.top + 14f * density + pillH,
            pillH,
            pillH,
            pillPaint
        )

        if (building) {
            drawBuilding(canvas, density)
        } else {
            drawLooks(canvas, density)
        }
        if (caption.isNotEmpty()) {
            val baseline = top + phoneH + captionGap - textPaint.fontMetrics.ascent
            canvas.drawText(caption, width / 2f, baseline, textPaint)
        }
    }

    /** One screen, then two, then three. */
    private fun drawLooks(canvas: Canvas, density: Float) {
        val shown = phase.toInt().coerceIn(0, 2) + 1
        val cardGap = 8f * density
        val cardW = (body.width() - 40f * density - cardGap * 2f) / 3f
        val cardH = cardW * 1.4f
        val rowLeft = body.left + 20f * density
        val rowTop = body.centerY() - cardH / 2f
        for (i in 0 until shown) {
            val x = rowLeft + i * (cardW + cardGap)
            card.set(x, rowTop, x + cardW, rowTop + cardH)
            canvas.drawRoundRect(card, 6f * density, 6f * density, fill)
            canvas.drawRoundRect(card, 6f * density, 6f * density, stroke)
        }
    }

    /** The same arrow as the Build button, falling onto a shelf. */
    private fun drawBuilding(canvas: Canvas, density: Float) {
        val shelfY = body.bottom - 42f * density
        val inset = 36f * density
        stroke.strokeWidth = 3f * density
        canvas.drawLine(body.left + inset, shelfY, body.right - inset, shelfY, stroke)
        stroke.strokeWidth = 2f * density

        // Most of the loop is the fall. The last moment holds the arrow on the shelf.
        val travel = if (phase < 2.4f) phase / 2.4f else 1f
        val startY = body.top + 40f * density
        val endY = shelfY - 40f * density
        val y = startY + (endY - startY) * travel
        val cx = body.centerX()
        val shaftW = 10f * density
        val shaftH = 24f * density
        val headW = 28f * density
        val headH = 16f * density
        canvas.drawRect(cx - shaftW / 2f, y, cx + shaftW / 2f, y + shaftH, mark)
        arrow.reset()
        arrow.moveTo(cx - headW / 2f, y + shaftH - 1f)
        arrow.lineTo(cx + headW / 2f, y + shaftH - 1f)
        arrow.lineTo(cx, y + shaftH + headH)
        arrow.close()
        canvas.drawPath(arrow, mark)
    }
}
