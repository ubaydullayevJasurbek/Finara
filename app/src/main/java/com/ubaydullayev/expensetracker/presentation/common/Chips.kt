package com.ubaydullayev.expensetracker.presentation.common

import android.content.Context
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.google.android.material.chip.Chip
import com.ubaydullayev.expensetracker.R

/**
 * Tanlov chipi (bittasi tanlanadi): tanlangani ko'k, qolganlari oq, kulrang ramkali.
 * Add Money va Create goal oynalarida bir xil ko'rinishda.
 */
fun Context.finaraChoiceChip(label: CharSequence): Chip = Chip(this).apply {
    id = View.generateViewId()
    text = label
    isCheckable = true
    isCheckedIconVisible = false
    chipBackgroundColor = ContextCompat.getColorStateList(context, R.color.chip_bg_selector)
    setTextColor(ContextCompat.getColorStateList(context, R.color.chip_text_selector))
    chipStrokeColor = ContextCompat.getColorStateList(context, R.color.chip_stroke_selector)
    chipStrokeWidth = resources.displayMetrics.density
    chipCornerRadius = 20f * resources.displayMetrics.density
    typeface = ResourcesCompat.getFont(context, R.font.inter_medium)
}
