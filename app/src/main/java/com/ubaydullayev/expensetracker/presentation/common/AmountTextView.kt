package com.ubaydullayev.expensetracker.presentation.common

import android.content.Context
import android.text.TextPaint
import android.util.AttributeSet
import android.util.TypedValue
import androidx.appcompat.widget.AppCompatTextView
import com.ubaydullayev.expensetracker.R
import kotlin.math.max

/**
 * Summalar uchun TextView: raqam joyga sig'masa, shrift asta-sekin kichrayadi.
 *
 * So'mda summalar uzun bo'ladi ("12 450 000 soʻm"), shuning uchun katta shriftli balans
 * ekrandan chiqib ketar yoki ikki qatorga bo'linardi. Bu view:
 * - doim bitta qatorda, raqam bo'linmaydi;
 * - XML dagi textSize - eng katta o'lcham; joy yetmasa [minTextSize] gacha kichrayadi;
 *   summa qisqarsa yana kattalashadi;
 * - raqamlar bir xil kenglikda (tabular figures): summa yangilanganda "sakramaydi".
 *
 * Android'ning autoSize'idan farqi: wrap_content kenglikda ham ishlaydi, shuning uchun
 * mavjud layout'larni o'zgartirmasdan ishlatiladi. Kichrayish ota-view bergan kenglikka qarab.
 */
class AmountTextView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = android.R.attr.textViewStyle,
) : AppCompatTextView(context, attrs, defStyleAttr) {

    /** XML dagi o'lcham - eng kattasi. */
    private val maxTextSizePx: Float = textSize
    private val minTextSizePx: Float
    private val measurePaint = TextPaint()

    init {
        val a = context.obtainStyledAttributes(attrs, R.styleable.AmountTextView, defStyleAttr, 0)
        minTextSizePx = a.getDimension(R.styleable.AmountTextView_amountMinTextSize, maxTextSizePx * DEFAULT_MIN_RATIO)
            .coerceAtMost(maxTextSizePx)
        a.recycle()
        maxLines = 1
        isSingleLine = true
        fontFeatureSettings = "tnum"
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val mode = MeasureSpec.getMode(widthMeasureSpec)
        val available = MeasureSpec.getSize(widthMeasureSpec) - compoundPaddingLeft - compoundPaddingRight
        if (mode != MeasureSpec.UNSPECIFIED && available > 0) {
            val size = fittingSize(text?.toString().orEmpty(), available.toFloat())
            if (size != textSize) super.setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    override fun onTextChanged(text: CharSequence?, start: Int, lengthBefore: Int, lengthAfter: Int) {
        super.onTextChanged(text, start, lengthBefore, lengthAfter)
        // Kenglik o'zgarmagan (match_parent) bo'lsa ham qayta o'lchansin: yangi summa uzunroq bo'lishi mumkin
        if (lengthBefore != lengthAfter) requestLayout()
    }

    /** Eng katta o'lcham, unda matn [available] ga sig'adi (lekin [minTextSizePx] dan kichik emas). */
    private fun fittingSize(text: String, available: Float): Float {
        if (text.isEmpty()) return maxTextSizePx
        measurePaint.set(paint)
        measurePaint.textSize = maxTextSizePx
        val fullWidth = measurePaint.measureText(text)
        if (fullWidth <= available) return maxTextSizePx

        // Kenglik shrift o'lchamiga deyarli proporsional: birinchi taxmin, keyin aniqlash
        var size = max(minTextSizePx, maxTextSizePx * available / fullWidth)
        measurePaint.textSize = size
        while (size > minTextSizePx && measurePaint.measureText(text) > available) {
            size = max(minTextSizePx, size - STEP_PX)
            measurePaint.textSize = size
        }
        return size
    }

    private companion object {
        const val DEFAULT_MIN_RATIO = 0.55f
        const val STEP_PX = 1f
    }
}
