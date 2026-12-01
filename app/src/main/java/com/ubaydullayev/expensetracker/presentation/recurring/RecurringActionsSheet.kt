package com.ubaydullayev.expensetracker.presentation.recurring

import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.ubaydullayev.expensetracker.R
import com.ubaydullayev.expensetracker.data.local.database.AppDatabase
import com.ubaydullayev.expensetracker.data.repository.RecurringBillRepositoryImpl
import com.ubaydullayev.expensetracker.databinding.ItemProfileRowBinding
import com.ubaydullayev.expensetracker.databinding.SheetRecurringActionsBinding
import com.ubaydullayev.expensetracker.domain.model.RecurringBill
import com.ubaydullayev.expensetracker.domain.model.RecurringSchedule
import com.ubaydullayev.expensetracker.presentation.common.DialogTone
import com.ubaydullayev.expensetracker.presentation.common.setFinaraTitle
import com.ubaydullayev.expensetracker.presentation.common.showFinara
import com.ubaydullayev.expensetracker.presentation.common.tintPositiveDanger
import com.ubaydullayev.expensetracker.utils.CategoryStyleProvider
import com.ubaydullayev.expensetracker.utils.formatAmount
import kotlinx.coroutines.launch

/** To'lovni bosganda: Mark as paid, Edit, Pause/Resume, Delete. */
class RecurringActionsSheet : BottomSheetDialogFragment() {

    private var _binding: SheetRecurringActionsBinding? = null
    private val binding get() = _binding!!

    private val billId: Long by lazy { requireArguments().getLong(ARG_BILL_ID) }
    private var bill: RecurringBill? = null

    private val repository by lazy {
        RecurringBillRepositoryImpl(AppDatabase.getInstance(requireContext().applicationContext))
    }

    override fun getTheme(): Int = R.style.AppBottomSheetDialogTheme

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = SheetRecurringActionsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        with(binding) {
            rowPaid.root.setOnClickListener { markPaid() }
            rowEdit.root.setOnClickListener {
                findNavController().navigate(
                    R.id.action_recurringActionsSheet_to_editRecurringSheet,
                    bundleOf(ARG_BILL_ID to billId)
                )
            }
            rowPause.root.setOnClickListener { togglePause() }
            rowDelete.root.setOnClickListener { confirmDelete() }
        }
        loadBill()
    }

    private fun loadBill() {
        viewLifecycleOwner.lifecycleScope.launch {
            val loaded = repository.getById(billId)
            if (loaded == null) {
                dismiss()
                return@launch
            }
            bill = loaded
            render(loaded)
        }
    }

    private fun render(bill: RecurringBill) = with(binding) {
        val style = CategoryStyleProvider.getStyle(bill.category)
        ivBillIcon.setImageResource(style.iconRes)
        ivBillIcon.imageTintList = ColorStateList.valueOf(style.textColor)
        iconTile.background = GradientDrawable().apply {
            cornerRadius = 14f * resources.displayMetrics.density
            setColor(style.iconBgColor)
        }
        tvBillName.text = bill.title
        tvBillSummary.text = getString(
            R.string.recurring_actions_summary,
            formatAmount(bill.amount),
            getString(RecurringUi.frequencyLabel(bill.frequency)),
            RecurringUi.shortDate(bill.nextDue)
        )

        rowPaid.setup(
            R.drawable.ic_check, R.string.recurring_action_paid,
            subtitle = getString(R.string.recurring_action_paid_sub, formatAmount(bill.amount)),
            tileColor = R.color.fin_success_tint, iconColor = R.color.fin_success
        )
        rowEdit.setup(R.drawable.ic_edit, R.string.recurring_action_edit)
        if (bill.isPaused) {
            rowPause.setup(R.drawable.ic_play, R.string.recurring_action_resume)
        } else {
            rowPause.setup(
                R.drawable.ic_pause, R.string.recurring_action_pause,
                subtitle = getString(R.string.recurring_action_pause_sub),
                tileColor = R.color.fin_warning_tint, iconColor = R.color.fin_warning
            )
        }
        rowDelete.setup(
            R.drawable.ic_delete, R.string.recurring_action_delete,
            tileColor = R.color.fin_error_tint, iconColor = R.color.fin_error, titleColor = R.color.fin_error
        )

        // To'xtatilgan to'lovni "to'lash" ma'nosiz: avval Resume
        rowPaid.root.visibility = if (bill.isPaused) View.GONE else View.VISIBLE
        dividerPaid.visibility = rowPaid.root.visibility
    }

    private fun markPaid() {
        val current = bill ?: return
        val appContext = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            repository.markPaid(current)
            val next = RecurringSchedule.markPaid(current).nextDue
            Toast.makeText(
                appContext,
                appContext.getString(R.string.recurring_paid_toast, current.title, RecurringUi.shortDate(next)),
                Toast.LENGTH_SHORT
            ).show()
            dismiss()
        }
    }

    private fun togglePause() {
        val current = bill ?: return
        val appContext = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            repository.update(current.copy(isPaused = !current.isPaused))
            val message = if (current.isPaused) R.string.recurring_resumed_toast else R.string.recurring_paused_toast
            Toast.makeText(appContext, appContext.getString(message, current.title), Toast.LENGTH_SHORT).show()
            dismiss()
        }
    }

    private fun confirmDelete() {
        val current = bill ?: return
        MaterialAlertDialogBuilder(requireContext())
            .setFinaraTitle(R.string.recurring_delete_title, R.drawable.ic_delete, DialogTone.DANGER)
            .setMessage(getString(R.string.recurring_delete_message, current.title))
            .setNegativeButton(R.string.recurring_cancel, null)
            .setPositiveButton(R.string.recurring_delete) { _, _ -> delete(current) }
            .showFinara()
            .tintPositiveDanger()
    }

    private fun delete(bill: RecurringBill) {
        val appContext = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            repository.delete(bill)
            Toast.makeText(appContext, R.string.recurring_deleted_toast, Toast.LENGTH_SHORT).show()
            dismiss()
        }
    }

    private fun ItemProfileRowBinding.setup(
        @DrawableRes icon: Int,
        @StringRes title: Int,
        subtitle: String? = null,
        @ColorRes tileColor: Int = R.color.fin_blue_tint,
        @ColorRes iconColor: Int = R.color.fin_blue,
        @ColorRes titleColor: Int = R.color.fin_navy,
    ) {
        val ctx = root.context
        ivRowIcon.setImageResource(icon)
        ivRowIcon.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, iconColor))
        cardRowIcon.setCardBackgroundColor(ContextCompat.getColor(ctx, tileColor))
        tvRowTitle.setText(title)
        tvRowTitle.setTextColor(ContextCompat.getColor(ctx, titleColor))
        tvRowSubtitle.visibility = if (subtitle != null) View.VISIBLE else View.GONE
        tvRowSubtitle.text = subtitle
        tvRowValue.visibility = View.GONE
        switchRow.visibility = View.GONE
        ivChevron.visibility = View.GONE
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val ARG_BILL_ID = "billId"
    }
}
