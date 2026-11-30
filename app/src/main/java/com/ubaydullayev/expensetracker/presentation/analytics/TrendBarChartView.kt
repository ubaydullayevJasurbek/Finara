package com.ubaydullayev.expensetracker.presentation.analytics

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.ubaydullayev.expensetracker.R

/**
 * Oylar bo'yicha daromad (yashil) va xarajat (to'q sariq) juft ustunlari.
 * Tanlangan oy to'liq rangda, qolganlari xira. Ustunni bosish - [onMonthClick].
 */
class TrendBarChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    data class Bar(val label: String, val income: Double, val expense: Double)

    var onMonthClick: ((index: Int) -> Unit)? = null

    private var bars: List<Bar> = emptyList()
    private var selected = -1
    private var progress = 1f
    private var animator: ValueAnimator? = null

    private val incomeColor = ContextCompat.getColor(context, R.color.analytics_income)
    private val expenseColor = ContextCompat.getColor(context, R.color.fin_orange)

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
        color = ContextCompat.getColor(context, R.color.fin_border)
        pathEffect = DashPathEffect(floatArrayOf(dp(4f), dp(4f)), 0f)
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(11f)
        textAlign = Paint.Align.CENTER
        typeface = ResourcesCompat.getFont(context, R.font.inter_medium)
    }
    private val selectedBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.fin_blue_tint)
    }

    private val secondaryText = ContextCompat.getColor(context, R.color.fin_text_secondary)
    private val navyText = ContextCompat.getColor(context, R.color.fin_navy)
    private val rect = RectF()

    /** Ma'lumot o'zgarsa ustunlar pastdan o'sadi; faqat tanlov o'zgarsa - animatsiyasiz. */
    fun setData(newBars: List<Bar>, selectedIndex: Int, animate: Boolean) {
        val dataChanged = newBars != bars
        bars = newBars
        selected = selectedIndex
        contentDescription = newBars.getOrNull(selectedIndex)?.label
        if (dataChanged && animate) {
            animator?.cancel()
            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 600
                interpolator = DecelerateInterpolator()
                addUpdateListener {
                    progress = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        } else if (animator?.isRunning != true) {
            progress = 1f
        }
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desired = dp(180f).toInt()
        setMeasuredDimension(
            MeasureSpec.getSize(widthMeasureSpec),
            resolveSize(desired, heightMeasureSpec),
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (bars.isEmpty()) return

        val labelArea = dp(26f)
        val top = dp(10f)
        val chartBottom = height - labelArea
        val chartHeight = chartBottom - top
        val slot = width.toFloat() / bars.size
        val barWidth = (slot * 0.24f).coerceAtMost(dp(14f))
        val gap = dp(3f)
        val maxValue = bars.maxOf { maxOf(it.income, it.expense) }.takeIf { it > 0.0 } ?: 1.0

        // Yordamchi chiziqlar: 0%, 50%, 100%
        for (fraction in floatArrayOf(0f, 0.5f, 1f)) {
            val y = chartBottom - chartHeight * fraction
            canvas.drawLine(0f, y, width.toFloat(), y, gridPaint)
        }

        bars.forEachIndexed { index, bar ->
            val centerX = slot * index + slot / 2f
            val isSelected = index == selected

            if (isSelected) {
                rect.set(centerX - slot / 2f + dp(3f), 0f, centerX + slot / 2f - dp(3f), height.toFloat())
                canvas.drawRoundRect(rect, dp(12f), dp(12f), selectedBgPaint)
            }

            val alpha = if (isSelected || selected < 0) 255 else 110
            drawBar(canvas, centerX - gap / 2f - barWidth, barWidth, bar.income, maxValue, chartBottom, chartHeight, incomeColor, alpha)
            drawBar(canvas, centerX + gap / 2f, barWidth, bar.expense, maxValue, chartBottom, chartHeight, expenseColor, alpha)

            labelPaint.color = if (isSelected) navyText else secondaryText
            labelPaint.isFakeBoldText = isSelected
            canvas.drawText(bar.label, centerX, height - dp(8f), labelPaint)
        }
    }

    private fun drawBar(
        canvas: Canvas, left: Float, width: Float, value: Double, max: Double,
        bottom: Float, chartHeight: Float, color: Int, alpha: Int,
    ) {
        val minVisible = if (value > 0.0) dp(3f) else 0f
        val h = maxOf((value / max).toFloat() * chartHeight, minVisible) * progress
        if (h <= 0f) return
        barPaint.color = color
        barPaint.alpha = alpha
        rect.set(left, bottom - h, left + width, bottom)
        val r = minOf(width / 2f, h / 2f)
        canvas.drawRoundRect(rect, r, r, barPaint)
        // Pastki burchaklar to'g'ri bo'lsin (ustun asosga "o'tirsin")
        if (h > r) canvas.drawRect(left, bottom - r, left + width, bottom, barPaint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (bars.isEmpty() || onMonthClick == null) return super.onTouchEvent(event)
        when (event.action) {
            MotionEvent.ACTION_DOWN -> return true
            MotionEvent.ACTION_UP -> {
                val index = (event.x / (width.toFloat() / bars.size)).toInt().coerceIn(0, bars.lastIndex)
                performClick()
                if (index != selected) onMonthClick?.invoke(index)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean = super.performClick()

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }

    private fun dp(v: Float) = v * resources.displayMetrics.density
    private fun sp(v: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)
}
