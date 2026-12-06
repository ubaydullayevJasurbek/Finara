package com.ubaydullayev.expensetracker.presentation.savinggoals

import com.ubaydullayev.expensetracker.utils.CategoryLabels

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
import com.ubaydullayev.expensetracker.domain.model.GoalPlan
import com.ubaydullayev.expensetracker.domain.model.GoalStatus
import com.ubaydullayev.expensetracker.domain.model.SavingGoal
import com.ubaydullayev.expensetracker.presentation.common.finaraChoiceChip
import com.ubaydullayev.expensetracker.utils.CurrencyFormatter
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Yangi jamg'arma maqsadi yoki mavjudini tahrirlash (goalId argumenti berilsa).
 * Saving Goals'dagi "+", maqsad amallari (Edit) va Add Money'dan (maqsad yo'q bo'lsa) ochiladi.
 */
class CreateGoalSheet : BottomSheetDialogFragment() {

    private var _binding: SheetCreateGoalBinding? = null
    private val binding get() = _binding!!

    /** Standart muddat - 6 oydan keyin. */
    private val targetDate: Calendar = Calendar.getInstance().apply { add(Calendar.MONTH, 6) }

    private var category = CATEGORIES.first()
    private var priority = PRIORITY_MEDIUM

    /** Tahrirlanayotgan maqsad (null - yangi maqsad). */
    private var editing: SavingGoal? = null
    private val editingId: Long by lazy { arguments?.getLong("goalId", -1L) ?: -1L }

    private val repository by lazy {
        SavingGoalRepositoryImpl(AppDatabase.getInstance(requireContext().applicationContext).savingGoalDao())
    }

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
        binding.btnCreateGoal.setOnClickListener { saveGoal() }

        if (editingId > 0 && savedInstanceState == null) loadForEditing()
    }

    private fun loadForEditing() {
        binding.tvSheetTitle.setText(R.string.goal_edit_title)
        binding.tvSheetSubtitle.visibility = View.GONE
        binding.btnCreateGoal.setText(R.string.goal_save_changes)
        viewLifecycleOwner.lifecycleScope.launch {
            val goal = repository.getGoalById(editingId) ?: return@launch dismiss()
            editing = goal
            binding.etGoalName.setText(goal.title)
            binding.etGoalTarget.setText(plainNumber(CurrencyFormatter.fromHome(goal.targetAmount)))
            checkChip(binding.chipGroupCategory, CATEGORIES.indexOfFirst { it.equals(goal.category, true) })
            checkChip(binding.chipGroupPriority, PRIORITIES.indexOf(goal.priority.uppercase()))
            GoalPlan.parseMonth(goal.targetDate)?.let { month ->
                targetDate.timeInMillis = month.timeInMillis
                renderTargetDate()
            }
        }
    }

    private fun checkChip(group: ViewGroup, index: Int) {
        if (index >= 0) (group.getChildAt(index) as? Chip)?.isChecked = true
    }

    /** 1500.0 -> "1500", 12.5 -> "12.5" (maydonda ortiqcha ".0" bo'lmasin). */
    private fun plainNumber(value: Double): String =
        java.math.BigDecimal(value).setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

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
            val chip = requireContext().finaraChoiceChip(CategoryLabels.of(requireContext(), name))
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
        binding.tvTargetDate.text = GoalPlan.displayMonth(monthYear())
    }

    /** Bazada saqlanadigan ko'rinish (doim inglizcha, GoalPlan.parseMonth o'qiydi). */
    private fun monthYear(): String = SimpleDateFormat("MMM yyyy", Locale.US).format(targetDate.time)

    private fun saveGoal() {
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
        val targetHome = CurrencyFormatter.toHome(target)
        val appContext = requireContext().applicationContext
        val original = editing

        viewLifecycleOwner.lifecycleScope.launch {
            if (original == null) {
                repository.addGoal(
                    SavingGoal(
                        id = 0,
                        title = name,
                        category = category,
                        estimatedDate = "",
                        priority = priority,
                        targetDate = monthYear(),
                        currentAmount = 0.0,
                        targetAmount = targetHome,
                        status = GoalStatus.ACTIVE
                    )
                )
                Toast.makeText(appContext, appContext.getString(R.string.goal_created, name), Toast.LENGTH_SHORT).show()
            } else {
                // Maqsad summasi kamaytirilib, jamg'arilgan summa yetib qolsa - bajarilgan bo'ladi;
                // oshirilsa - yana faol
                val status = if (original.currentAmount >= targetHome) GoalStatus.COMPLETED else GoalStatus.ACTIVE
                repository.updateGoal(
                    original.copy(
                        title = name,
                        category = category,
                        priority = priority,
                        targetDate = monthYear(),
                        targetAmount = targetHome,
                        status = status
                    )
                )
                Toast.makeText(appContext, R.string.goal_saved, Toast.LENGTH_SHORT).show()
            }
            findNavController().popBackStack()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private companion object {
        /** Kategoriyalar (ikonka va ranglari GoalStyle.kt da). */
        val CATEGORIES = listOf("Travel", "Safety", "Tech", "Home", "Education", "Other")

        const val PRIORITY_HIGH = "HIGH"
        const val PRIORITY_MEDIUM = "MEDIUM"
        const val PRIORITY_LOW = "LOW"
        val PRIORITIES = listOf(PRIORITY_HIGH, PRIORITY_MEDIUM, PRIORITY_LOW)
    }
}
