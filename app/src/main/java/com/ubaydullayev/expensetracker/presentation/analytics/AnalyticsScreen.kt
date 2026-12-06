package com.ubaydullayev.expensetracker.presentation.analytics

import com.ubaydullayev.expensetracker.utils.CategoryLabels

import android.content.res.ColorStateList
import android.graphics.Outline
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.TextView
import androidx.annotation.ColorRes
import androidx.core.content.ContextCompat
import androidx.core.view.doOnPreDraw
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.FragmentNavigatorExtras
import androidx.navigation.fragment.findNavController
import androidx.navigation.fragment.navArgs
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.transition.Hold
import com.ubaydullayev.expensetracker.R
import com.ubaydullayev.expensetracker.adapter.transactionadapter.TransactionsAdapter
import com.ubaydullayev.expensetracker.data.local.database.AppDatabase
import com.ubaydullayev.expensetracker.data.repository.TransactionRepositoryImpl
import com.ubaydullayev.expensetracker.databinding.ItemAnalyticsCategoryBinding
import com.ubaydullayev.expensetracker.databinding.ScreenAnalyticsBinding
import com.ubaydullayev.expensetracker.domain.model.AnalyticsCalculator
import com.ubaydullayev.expensetracker.domain.model.CategorySpend
import com.ubaydullayev.expensetracker.domain.model.MonthAnalytics
import com.ubaydullayev.expensetracker.domain.model.Transaction
import com.ubaydullayev.expensetracker.presentation.common.BaseViewModelFragment
import com.ubaydullayev.expensetracker.presentation.common.FinaraMotion
import com.ubaydullayev.expensetracker.presentation.common.applySystemBarInsetsAsPadding
import com.ubaydullayev.expensetracker.utils.CategoryStyleProvider
import com.ubaydullayev.expensetracker.utils.formatAmount
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Analytics: tanlangan oy bo'yicha xarajat tahlili.
 * Hero (sarf, daromad, sof, tejash foizi) -> 6 oylik grafik -> kategoriyalar (donut + ro'yxat)
 * -> o'tgan oy bilan solishtirish -> eng katta xarajatlar.
 * Home (daromad/xarajat bloki, Insight) va Transactions (hero'dagi grafik tugmasi) dan ochiladi.
 */
class AnalyticsScreen :
    BaseViewModelFragment<ScreenAnalyticsBinding, AnalyticsViewModel>(AnalyticsViewModel::class.java) {

    // Hero status bar ostiga cho'ziladi; ikonkalar oq. Pastki inset (navigatsiya paneli) qoladi.
    override val insetTop: Boolean = false
    override val lightStatusBars: Boolean = false

    private val args: AnalyticsScreenArgs by navArgs()

    override val viewModelFactory: ViewModelProvider.Factory
        get() {
            val database = AppDatabase.getInstance(requireContext())
            return AnalyticsViewModelFactory(
                transactionRepository = TransactionRepositoryImpl(database.transactionDao()),
                initialMonthOffset = args.monthOffset,
            )
        }

    private lateinit var topExpensesAdapter: TransactionsAdapter

    /** Grafiklar ekran ochilganda bir marta "o'sadi"; oy almashganda ham silliq yangilanadi. */
    private var chartsShown = false

    override fun inflateBinding(inflater: LayoutInflater, container: ViewGroup?) =
        ScreenAnalyticsBinding.inflate(inflater, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        chartsShown = false

        // Detail'dan qaytganda qator joyiga "yig'ilishi" uchun ro'yxat chizilishini kutamiz
        postponeEnterTransition()
        (view.parent as? ViewGroup)?.doOnPreDraw { startPostponedEnterTransition() }

        setupHero()
        setupTopExpenses()
        setupClickListeners()
        observeData()
    }

    private fun setupHero() {
        // Bezak halqalari pastki yumaloq burchaklardan chiqmasin (Transactions bilan bir xil)
        val radius = 30f * resources.displayMetrics.density
        binding.heroContainer.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, -radius.toInt(), view.width, view.height, radius)
            }
        }
        binding.heroContainer.clipToOutline = true
        binding.heroContainer.applySystemBarInsetsAsPadding(
            applyLeft = false,
            applyTop = true,
            applyRight = false,
            applyBottom = false,
        )
    }

    private fun setupTopExpenses() {
        topExpensesAdapter = TransactionsAdapter(emptyList(), ::openTransaction)
        binding.rvTopExpenses.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = topExpensesAdapter
            isNestedScrollingEnabled = false
        }
    }

    private fun setupClickListeners() {
        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        binding.btnPrevMonth.setOnClickListener { viewModel.previousMonth() }
        binding.btnNextMonth.setOnClickListener { viewModel.nextMonth() }
    }

    private fun openTransaction(transaction: Transaction, row: View) {
        val action = AnalyticsScreenDirections.actionAnalyticsScreenToTransactionDetailScreen(transaction.id)
        // Transactions ekranidagi kabi: qator Detail ekraniga kengayadi
        exitTransition = Hold().apply { duration = FinaraMotion.CONTAINER_MS }
        reenterTransition = null
        val extras = FragmentNavigatorExtras(row to getString(R.string.transition_transaction_detail))
        findNavController().navigate(action, extras)
    }

    private fun observeData() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.monthOffset.collect { offset ->
                        // Kelajak oyga o'tib bo'lmaydi: joriy oyda "keyingi" tugmasi o'chiq
                        val canGoNext = offset < 0
                        binding.btnNextMonth.isEnabled = canGoNext
                        binding.btnNextMonth.alpha = if (canGoNext) 1f else 0.35f
                    }
                }
                launch {
                    viewModel.analytics.collect { analytics ->
                        if (analytics != null) bind(analytics)
                    }
                }
            }
        }
    }

    private fun bind(a: MonthAnalytics) {
        val animate = !chartsShown
        chartsShown = true

        bindHero(a)
        bindTrend(a, animate)

        binding.cardEmpty.isVisible = a.isEmpty
        binding.contentContainer.isVisible = !a.isEmpty
        if (a.isEmpty) {
            binding.tvEmptyTitle.text = getString(R.string.analytics_empty_title, monthName(a.year, a.month))
            return
        }

        bindCategories(a)
        bindComparison(a)

        binding.cardTopExpenses.isVisible = a.topExpenses.isNotEmpty()
        topExpensesAdapter.updateData(a.topExpenses)
    }

    private fun bindHero(a: MonthAnalytics) {
        binding.tvMonth.text = monthLabel(a.year, a.month)
        binding.tvSpentAmount.text = formatAmount(a.expense)
        binding.tvHeroIncome.text = formatAmount(a.income)
        binding.tvHeroNet.text = (if (a.net >= 0) "+" else "−") + formatAmount(abs(a.net))
        binding.tvHeroSaved.text = a.savingsRatePercent
            ?.let { "${it.coerceAtLeast(-999)}%" }
            ?: getString(R.string.analytics_no_value)
    }

    private fun bindTrend(a: MonthAnalytics, animate: Boolean) {
        val bars = a.trend.map {
            TrendBarChartView.Bar(shortMonth(it.year, it.month), it.income, it.expense)
        }
        binding.trendChart.setData(bars, a.selectedTrendIndex, animate)
        binding.trendChart.onMonthClick = { index ->
            a.trend.getOrNull(index)?.let { viewModel.selectMonth(it.offset) }
        }
        binding.tvLegendIncome.text = formatAmount(a.income)
        binding.tvLegendExpense.text = formatAmount(a.expense)
    }

    private fun bindCategories(a: MonthAnalytics) {
        binding.tvCategoriesSubtitle.text =
            resources.getQuantityString(R.plurals.analytics_categories_count, a.categories.size, a.categories.size)
        binding.tvDonutTotal.text = formatAmount(a.expense)

        val slices = AnalyticsCalculator.chartSlices(a.categories)
        val inDonut = slices.map { it.category }.toSet()
        binding.donutChart.setSlices(
            slices.map { DonutChartView.Slice(it.share.toFloat(), CategoryChartColors.colorOf(it.category)) },
            animate = true, // har oy almashganda halqa qaytadan to'ladi
        )

        val list = binding.categoryList
        list.removeAllViews()
        val inflater = LayoutInflater.from(list.context)
        a.categories.forEach { category ->
            // Donutda "Other"ga tushgan kategoriyalar ro'yxatda ham kulrang chiziq bilan
            val color = CategoryChartColors.colorOf(
                if (category.category in inDonut) category.category else AnalyticsCalculator.OTHER
            )
            val row = ItemAnalyticsCategoryBinding.inflate(inflater, list, false)
            bindCategoryRow(row, category, color)
            list.addView(row.root)
        }
    }

    private fun bindCategoryRow(row: ItemAnalyticsCategoryBinding, c: CategorySpend, color: Int) {
        val style = CategoryStyleProvider.getStyle(c.category)
        row.ivCategoryIcon.setImageResource(style.iconRes)
        row.iconTile.backgroundTintList = ColorStateList.valueOf(style.iconBgColor)
        row.tvCategoryName.text = CategoryLabels.of(requireContext(), c.category)
        row.tvCategoryAmount.text = formatAmount(c.amount)
        row.tvCategoryShare.text = getString(
            R.string.analytics_share,
            c.sharePercent,
            resources.getQuantityString(R.plurals.analytics_tx_count, c.transactionCount, c.transactionCount),
        )
        bindChange(row.pillCategoryChange, c.changePercent, higherIsBetter = false, showNew = true)
        row.progressCategory.setIndicatorColor(color)
        row.progressCategory.setProgressCompat((c.share * 1000).roundToInt(), true)
    }

    private fun bindComparison(a: MonthAnalytics) {
        val previous = Calendar.getInstance().apply {
            clear()
            set(a.year, a.month, 1)
            add(Calendar.MONTH, -1)
        }
        binding.tvCompareTitle.text = getString(
            R.string.analytics_compare_title,
            monthName(previous.get(Calendar.YEAR), previous.get(Calendar.MONTH)),
        )

        binding.tvCmpSpending.text = formatAmount(a.expense)
        binding.tvCmpSpendingSub.text = getString(R.string.analytics_compare_was, formatAmount(a.previousExpense))
        bindChange(binding.pillCmpSpending, a.expenseChangePercent, higherIsBetter = false, showNew = false)

        binding.tvCmpIncome.text = formatAmount(a.income)
        binding.tvCmpIncomeSub.text = getString(R.string.analytics_compare_was, formatAmount(a.previousIncome))
        bindChange(binding.pillCmpIncome, a.incomeChangePercent, higherIsBetter = true, showNew = false)

        binding.tvCmpPerDay.text = formatAmount(a.averagePerDay)
        binding.tvCmpPerDaySub.text = getString(R.string.analytics_compare_days, a.daysCounted)

        val increase = a.biggestIncrease
        if (increase == null) {
            binding.tvCmpIncrease.text = getString(R.string.analytics_compare_none)
            binding.tvCmpIncreaseSub.isVisible = false
        } else {
            binding.tvCmpIncrease.text = CategoryLabels.of(requireContext(), increase.category)
            binding.tvCmpIncreaseSub.isVisible = true
            binding.tvCmpIncreaseSub.text = getString(
                R.string.analytics_compare_increase_value,
                formatAmount(increase.amount - increase.previousAmount),
            )
        }
    }

    /**
     * O'zgarish pill'i. Xarajat uchun o'sish - qizil, kamayish - yashil; daromad uchun teskari.
     * O'tgan oyda ma'lumot bo'lmasa: [showNew] - "New", aks holda pill yashiriladi.
     */
    private fun bindChange(pill: TextView, percent: Int?, higherIsBetter: Boolean, showNew: Boolean) {
        if (percent == null) {
            pill.isVisible = showNew
            if (showNew) pill.applyPill(getString(R.string.analytics_change_new), R.color.fin_blue_tint, R.color.fin_blue)
            return
        }
        pill.isVisible = true
        when {
            percent == 0 -> pill.applyPill(
                getString(R.string.analytics_change_same), R.color.fin_surface_muted, R.color.fin_text_secondary
            )
            (percent > 0) == higherIsBetter -> pill.applyPill(
                changeText(percent), R.color.fin_success_tint, R.color.fin_success
            )
            else -> pill.applyPill(changeText(percent), R.color.fin_error_tint, R.color.fin_error)
        }
    }

    private fun changeText(percent: Int): String =
        if (percent > 0) getString(R.string.analytics_change_up, percent.coerceAtMost(999))
        else getString(R.string.analytics_change_down, abs(percent))

    private fun TextView.applyPill(text: String, @ColorRes bg: Int, @ColorRes fg: Int) {
        this.text = text
        backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, bg))
        setTextColor(ContextCompat.getColor(context, fg))
    }

    /** "November 2026" (Transactions ekrani bilan bir xil format) */
    private fun monthLabel(year: Int, month: Int) = format("LLLL yyyy", year, month)

    /** "November" */
    private fun monthName(year: Int, month: Int) = format("LLLL", year, month)

    /** "Nov" */
    private fun shortMonth(year: Int, month: Int) = format("LLL", year, month)

    private fun format(pattern: String, year: Int, month: Int): String {
        val cal = Calendar.getInstance().apply { clear(); set(year, month, 1) }
        // "L" - mustaqil shakl: rus tilida "декабрь" ("декабря" emas). Til: AppText o'rnatgan
        return SimpleDateFormat(pattern, Locale.getDefault()).format(cal.time)
    }
}
