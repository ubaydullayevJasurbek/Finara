package com.ubaydullayev.expensetracker.presentation.savinggoals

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
import com.ubaydullayev.expensetracker.data.repository.SavingGoalRepositoryImpl
import com.ubaydullayev.expensetracker.databinding.SheetCreateGoalBinding
import com.ubaydullayev.expensetracker.domain.model.GoalStatus
import com.ubaydullayev.expensetracker.domain.model.SavingGoal
import com.ubaydullayev.expensetracker.presentation.common.finaraChoiceChip
import com.ubaydullayev.expensetracker.utils.CurrencyFormatter
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Yangi jamg'arma maqsadi. Saving Goals'dagi "+" tugmasidan va Add Money'dan
 * (maqsad yo'q bo'lsa) ochiladi.
 */
class CreateGoalSheet : BottomSheetDialogFragment() {

    private var _binding: SheetCreateGoalBinding? = null
    private val binding get() = _binding!!

    /** Standart muddat - 6 oydan keyin. */
    private val targetDate: Calendar = Calendar.getInstance().apply { add(Calendar.MONTH, 6) }

    private var category = CATEGORIES.first()
    private var priority = PRIORITY_MEDIUM

    override fun getTheme(): Int = R.style.AppBottomSheetDialogTheme

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = SheetCreateGoalBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.tilGoalTarget.hint = getString(R.string.goal_target_hint, CurrencyFormatter.current.symbol)
        binding.etGoalName.doAfterTextChanged { binding.tilGoalName.error = null }
        binding.etGoalTarget.doAfterTextChanged { binding.tilGoalTarget.error = null }

        setupCategoryChips()
        setupPriorityChips()
        renderTargetDate()
        binding.rowTargetDate.setOnClickListener { pickTargetDate() }
        binding.btnCreateGoal.setOnClickListener { createGoal() }
    }

    override fun onStart() {
        super.onStart()
        (dialog as? BottomSheetDialog)?.let { sheet ->
            sheet.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            sheet.behavior.skipCollapsed = true
            sheet.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        }
    }

    private fun setupCategoryChips() {
        CATEGORIES.forEachIndexed { index, name ->
            val chip = requireContext().finaraChoiceChip(name)
            chip.setOnCheckedChangeListener { _, checked -> if (checked) category = name }
            binding.chipGroupCategory.addView(chip)
            if (index == 0) chip.isChecked = true
        }
    }

    private fun setupPriorityChips() {
        val options = listOf(
            PRIORITY_HIGH to R.string.goal_priority_high,
            PRIORITY_MEDIUM to R.string.goal_priority_medium,
            PRIORITY_LOW to R.string.goal_priority_low
        )
        options.forEach { (value, label) ->
            val chip: Chip = requireContext().finaraChoiceChip(getString(label))
            chip.setOnCheckedChangeListener { _, checked -> if (checked) priority = value }
            binding.chipGroupPriority.addView(chip)
            if (value == priority) chip.isChecked = true
        }
    }

    private fun pickTargetDate() {
        val today = Calendar.getInstance()
        DatePickerDialog(
            requireContext(),
            R.style.RoundedDatePickerTheme,
            { _, year, month, day ->
                targetDate.set(year, month, day)
                renderTargetDate()
            },
            targetDate.get(Calendar.YEAR),
            targetDate.get(Calendar.MONTH),
            targetDate.get(Calendar.DAY_OF_MONTH)
        ).apply {
            datePicker.minDate = today.timeInMillis
        }.show()
    }

    private fun renderTargetDate() {
        binding.tvTargetDate.text = monthYear()
    }

    private fun monthYear(): String = SimpleDateFormat("MMM yyyy", Locale.US).format(targetDate.time)

    private fun createGoal() {
        val name = binding.etGoalName.text?.toString()?.trim().orEmpty()
        val target = binding.etGoalTarget.text?.toString()?.toDoubleOrNull()

        var valid = true
        if (name.isEmpty()) {
            binding.tilGoalName.error = getString(R.string.goal_name_required)
            valid = false
        }
        if (target == null || target <= 0.0) {
            binding.tilGoalTarget.error = getString(R.string.goal_target_required)
            valid = false
        }
        if (!valid || target == null) return

        binding.btnCreateGoal.isEnabled = false
        val goal = SavingGoal(
            id = 0,
            title = name,
            category = category,
            estimatedDate = "Est. ${monthYear()}",
            priority = priority,
            targetDate = monthYear(),
            currentAmount = 0.0,
            targetAmount = CurrencyFormatter.toHome(target),
            status = GoalStatus.ACTIVE
        )

        val appContext = requireContext().applicationContext
        val repository = SavingGoalRepositoryImpl(AppDatabase.getInstance(appContext).savingGoalDao())
        viewLifecycleOwner.lifecycleScope.launch {
            repository.addGoal(goal)
            Toast.makeText(appContext, appContext.getString(R.string.goal_created, name), Toast.LENGTH_SHORT).show()
            findNavController().popBackStack()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private companion object {
        /** GoalColorProvider'da rangi bor kategoriyalar birinchi. */
        val CATEGORIES = listOf("Travel", "Safety", "Tech", "Home", "Education", "Other")

        const val PRIORITY_HIGH = "HIGH"
        const val PRIORITY_MEDIUM = "MEDIUM"
        const val PRIORITY_LOW = "LOW"
    }
}
