package com.ubaydullayev.expensetracker.presentation.recurring

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.ubaydullayev.expensetracker.R
import com.ubaydullayev.expensetracker.adapter.recurringadapter.RecurringPaymentsAdapter
import com.ubaydullayev.expensetracker.data.local.database.AppDatabase
import com.ubaydullayev.expensetracker.data.repository.RecurringBillRepositoryImpl
import com.ubaydullayev.expensetracker.databinding.ScreenRecurringBinding
import com.ubaydullayev.expensetracker.domain.model.RecurringBill
import com.ubaydullayev.expensetracker.presentation.common.BaseViewModelFragment
import com.ubaydullayev.expensetracker.presentation.common.playEnterAnimationOnce
import com.ubaydullayev.expensetracker.utils.formatAmount
import kotlinx.coroutines.launch

/**
 * Recurring payments: oyiga jami, keyingi to'lov, faol va to'xtatilgan to'lovlar.
 * Qatorni bosish - amallar (RecurringActionsSheet), "+" - yangi to'lov (EditRecurringSheet).
 */
class RecurringScreen :
    BaseViewModelFragment<ScreenRecurringBinding, RecurringViewModel>(RecurringViewModel::class.java) {

    override val viewModelFactory: ViewModelProvider.Factory
        get() = RecurringViewModelFactory(RecurringBillRepositoryImpl(AppDatabase.getInstance(requireContext())))

    private lateinit var activeAdapter: RecurringPaymentsAdapter
    private lateinit var pausedAdapter: RecurringPaymentsAdapter

    override fun inflateBinding(inflater: LayoutInflater, container: ViewGroup?) =
        ScreenRecurringBinding.inflate(inflater, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        activeAdapter = RecurringPaymentsAdapter(onClick = ::openActions)
        pausedAdapter = RecurringPaymentsAdapter(onClick = ::openActions)
        listOf(binding.rvActive to activeAdapter, binding.rvPaused to pausedAdapter).forEach { (rv, adapter) ->
            rv.layoutManager = LinearLayoutManager(requireContext())
            rv.adapter = adapter
            rv.isNestedScrollingEnabled = false
        }

        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        val openNew = View.OnClickListener {
            findNavController().navigate(R.id.action_recurringScreen_to_editRecurringSheet)
        }
        binding.btnAddRecurring.setOnClickListener(openNew)
        binding.btnAddFirst.setOnClickListener(openNew)

        observeState()
    }

    private fun openActions(bill: RecurringBill) {
        findNavController().navigate(
            R.id.action_recurringScreen_to_recurringActionsSheet,
            bundleOf(RecurringActionsSheet.ARG_BILL_ID to bill.id)
        )
    }

    private fun observeState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { render(it) }
            }
        }
    }

    private fun render(state: RecurringUiState) = with(binding) {
        if (!state.loaded) return@with

        tvHeaderSubtitle.text = getString(R.string.recurring_header_subtitle, state.active.size, state.paused.size)

        summaryCard.isVisible = !state.isEmpty
        cardEmpty.isVisible = state.isEmpty
        tvMonthlyTotal.text = formatAmount(state.monthlyTotal)
        tvYearlyTotal.text = getString(R.string.recurring_per_year, formatAmount(state.monthlyTotal * 12))
        tvDueThisWeek.text = formatAmount(state.dueThisWeek)
        tvNextPayment.text = state.next?.let {
            getString(R.string.recurring_next_value, it.bill.title, RecurringUi.dueText(requireContext(), it.daysUntil))
        } ?: getString(R.string.recurring_next_none)

        tvActiveLabel.isVisible = state.active.isNotEmpty()
        rvActive.isVisible = state.active.isNotEmpty()
        activeAdapter.updateData(state.active)
        rvActive.playEnterAnimationOnce(state.active.isNotEmpty(), "recurring_active")

        tvPausedLabel.isVisible = state.paused.isNotEmpty()
        rvPaused.isVisible = state.paused.isNotEmpty()
        pausedAdapter.updateData(state.paused)
    }
}
