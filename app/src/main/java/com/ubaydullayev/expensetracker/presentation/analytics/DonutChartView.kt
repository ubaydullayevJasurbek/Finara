package com.ubaydullayev.expensetracker.presentation.analytics

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.core.content.ContextCompat
import com.ubaydullayev.expensetracker.R

/**
 * Kategoriyalar ulushi uchun halqa. Bo'laklar orasida kichik bo'shliq, soat yo'nalishida
 * tepadan boshlanadi. Markazdagi matnni layout beradi (ustiga TextView qo'yiladi).
 */
class DonutChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    data class Slice(val fraction: Float, val color: Int)

    private var slices: List<Slice> = emptyList()
    private var progress = 1f
    private var animator: ValueAnimator? = null

    private val stroke = dp(18f)
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = stroke
        color = ContextCompat.getColor(context, R.color.fin_surface_muted)
    }
    private val slicePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = stroke
        strokeCap = Paint.Cap.BUTT
    }
    private val bounds = RectF()

    fun setSlices(newSlices: List<Slice>, animate: Boolean) {
        if (newSlices == slices) return
        slices = newSlices
        animator?.cancel()
        if (animate) {
            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 700
                interpolator = DecelerateInterpolator()
                addUpdateListener {
                    progress = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        } else {
            progress = 1f
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val inset = stroke / 2f + dp(1f)
        val size = minOf(width, height).toFloat()
        val left = (width - size) / 2f
        val top = (height - size) / 2f
        bounds.set(left + inset, top + inset, left + size - inset, top + size - inset)

        canvas.drawArc(bounds, 0f, 360f, false, trackPaint)

        // Bitta bo'lak bo'lsa bo'shliq kerak emas
        val gap = if (slices.size > 1) 2.5f else 0f
        var start = -90f
        val total = 360f * progress
        for (slice in slices) {
            val sweep = 360f * slice.fraction
            val visibleEnd = minOf(start + sweep, -90f + total)
            val drawn = visibleEnd - start - gap
            if (drawn > 0f) {
                slicePaint.color = slice.color
                canvas.drawArc(bounds, start + gap / 2f, drawn, false, slicePaint)
            }
            start += sweep
            if (start >= -90f + total) break
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }

    private fun dp(v: Float) = v * resources.displayMetrics.density
}
