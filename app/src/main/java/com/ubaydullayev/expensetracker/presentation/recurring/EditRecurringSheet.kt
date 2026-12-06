package com.ubaydullayev.expensetracker.presentation.recurring

import android.app.DatePickerDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Toast
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.chip.Chip
import com.ubaydullayev.expensetracker.R
import com.ubaydullayev.expensetracker.data.local.database.AppDatabase
import com.ubaydullayev.expensetracker.data.repository.RecurringBillRepositoryImpl
import com.ubaydullayev.expensetracker.databinding.SheetEditRecurringBinding
import com.ubaydullayev.expensetracker.domain.model.RecurringBill
import com.ubaydullayev.expensetracker.domain.model.RecurringFrequency
import com.ubaydullayev.expensetracker.domain.model.RecurringSchedule
import com.ubaydullayev.expensetracker.presentation.common.finaraChoiceChip
import com.ubaydullayev.expensetracker.utils.CurrencyFormatter
import com.ubaydullayev.expensetracker.utils.TransactionCategory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Takroriy to'lovni qo'lda qo'shish yoki tahrirlash (billId argumenti berilsa).
 * Recurring payments ekranidagi "+" va amallar oynasidagi Edit'dan ochiladi.
 */
class EditRecurringSheet : BottomSheetDialogFragment() {

    private var _binding: SheetEditRecurringBinding? = null
    private val binding get() = _binding!!

    private val editingId: Long by lazy { arguments?.getLong(RecurringActionsSheet.ARG_BILL_ID, -1L) ?: -1L }
    private var editing: RecurringBill? = null

    private var categories: List<String> = emptyList()
    private var category: String = TransactionCategory.HOUSING
    private var frequency = RecurringFrequency.MONTHLY

    /** Standart: bir oydan keyin. */
    private val nextDate: Calendar = Calendar.getInstance().apply { add(Calendar.MONTH, 1) }

    private val repository by lazy {
        RecurringBillRepositoryImpl(AppDatabase.getInstance(requireContext().applicationContext))
    }

    override fun getTheme(): Int = R.style.AppBottomSheetDialogTheme

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = SheetEditRecurringBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.tilAmount.hint = getString(R.string.recurring_amount_hint, CurrencyFormatter.current.symbol)
        binding.etName.doAfterTextChanged { binding.tilName.error = null }
        binding.etAmount.doAfterTextChanged { binding.tilAmount.error = null }

        setupFrequencyChips()
        renderNextDate()
        binding.rowNextDate.setOnClickListener { pickNextDate() }
        binding.btnSave.setOnClickListener { save() }

        viewLifecycleOwner.lifecycleScope.launch {
            setupCategoryChips()
            if (editingId > 0 && savedInstanceState == null) loadForEditing()
        }
    }

    override fun onStart() {
        super.onStart()
        (dialog as? BottomSheetDialog)?.let { sheet ->
            sheet.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            sheet.behavior.skipCollapsed = true
            sheet.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        }
    }

    /** Xarajat kategoriyalari (Income'siz) + foydalanuvchi qo'shganlari. */
    private suspend fun setupCategoryChips() {
        val custom = AppDatabase.getInstance(requireContext().applicationContext)
            .customCategoryDao().getAllCustomCategories().first().map { it.name }
        categories = (TransactionCategory.ALL - TransactionCategory.INCOME + custom).distinct()
        val group = binding.chipGroupCategory
        group.removeAllViews()
        categories.forEach { name ->
            val chip = requireContext().finaraChoiceChip(name)
            chip.setOnCheckedChangeListener { _, checked -> if (checked) category = name }
            group.addView(chip)
            if (name == category) chip.isChecked = true
        }
    }

    private fun setupFrequencyChips() {
        RecurringFrequency.entries.forEach { value ->
            val chip: Chip = requireContext().finaraChoiceChip(getString(RecurringUi.frequencyLabel(value)))
            chip.tag = value
            chip.setOnCheckedChangeListener { _, checked -> if (checked) frequency = value }
            binding.chipGroupFrequency.addView(chip)
            if (value == frequency) chip.isChecked = true
        }
    }

    private suspend fun loadForEditing() {
        binding.tvSheetTitle.setText(R.string.recurring_edit_title)
        binding.tvSheetSubtitle.visibility = View.GONE
        binding.btnSave.setText(R.string.recurring_save)

        val bill = repository.getById(editingId) ?: return dismiss()
        editing = bill
        binding.etName.setText(bill.title)
        binding.etAmount.setText(plainNumber(CurrencyFormatter.fromHome(bill.amount)))

        // Kategoriya ro'yxatda bo'lmasa (masalan, o'chirilgan maxsus kategoriya) - qo'shiladi
        if (bill.category !in categories) {
            category = bill.category
            val chip = requireContext().finaraChoiceChip(bill.category)
            chip.setOnCheckedChangeListener { _, checked -> if (checked) category = bill.category }
            binding.chipGroupCategory.addView(chip, 0)
        }
        checkChip(binding.chipGroupCategory) { (it as Chip).text.toString() == bill.category }
        checkChip(binding.chipGroupFrequency) { it.tag == bill.frequency }

        nextDate.timeInMillis = bill.nextDue
        renderNextDate()
    }

    private fun checkChip(group: ViewGroup, match: (View) -> Boolean) {
        for (i in 0 until group.childCount) {
            val child = group.getChildAt(i)
            if (match(child)) {
                (child as Chip).isChecked = true
                return
            }
        }
    }

    private fun pickNextDate() {
        DatePickerDialog(
            requireContext(),
            R.style.RoundedDatePickerTheme,
            { _, year, month, day ->
                nextDate.set(year, month, day)
                renderNextDate()
            },
            nextDate.get(Calendar.YEAR),
            nextDate.get(Calendar.MONTH),
            nextDate.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    private fun renderNextDate() {
        binding.tvNextDate.text = SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEMMMdyyyy"), Locale.getDefault()).format(nextDate.time)
    }

    /** 1500.0 -> "1500", 12.5 -> "12.5" */
    private fun plainNumber(value: Double): String =
        java.math.BigDecimal(value).setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

    private fun save() {
        val name = binding.etName.text?.toString()?.trim().orEmpty()
        val amount = binding.etAmount.text?.toString()?.replace(',', '.')?.toDoubleOrNull()

        var valid = true
        if (name.isEmpty()) {
            binding.tilName.error = getString(R.string.recurring_name_required)
            valid = false
        }
        if (amount == null || amount <= 0.0) {
            binding.tilAmount.error = getString(R.string.recurring_amount_required)
            valid = false
        }
        if (!valid || amount == null) return

        binding.btnSave.isEnabled = false
        val appContext = requireContext().applicationContext
        val due = RecurringSchedule.startOfDay(nextDate.timeInMillis)
        val anchor = RecurringSchedule.dayOfMonth(due)
        val original = editing

        viewLifecycleOwner.lifecycleScope.launch {
            if (original == null) {
                repository.add(
                    RecurringBill(
                        title = name,
                        category = category,
                        amount = CurrencyFormatter.toHome(amount),
                        frequency = frequency,
                        nextDue = due,
                        anchorDay = anchor,
                    )
                )
                Toast.makeText(appContext, appContext.getString(R.string.recurring_created, name), Toast.LENGTH_SHORT).show()
            } else {
                repository.update(
                    original.copy(
                        title = name,
                        category = category,
                        amount = CurrencyFormatter.toHome(amount),
                        frequency = frequency,
                        nextDue = due,
                        anchorDay = anchor,
                    )
                )
                Toast.makeText(appContext, R.string.recurring_saved, Toast.LENGTH_SHORT).show()
            }
            findNavController().popBackStack()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
