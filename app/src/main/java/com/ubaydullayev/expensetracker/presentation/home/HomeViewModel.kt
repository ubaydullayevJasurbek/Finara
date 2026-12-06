package com.ubaydullayev.expensetracker.presentation.home

import javax.inject.Inject

import dagger.hilt.android.lifecycle.HiltViewModel

import com.ubaydullayev.expensetracker.utils.CategoryLabels

import com.ubaydullayev.expensetracker.core.locale.AppText

import com.ubaydullayev.expensetracker.R

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ubaydullayev.expensetracker.domain.model.Budget
import com.ubaydullayev.expensetracker.domain.model.SavingGoal
import com.ubaydullayev.expensetracker.domain.model.Transaction
import com.ubaydullayev.expensetracker.domain.model.RecurringSchedule
import com.ubaydullayev.expensetracker.domain.model.UpcomingBill
import com.ubaydullayev.expensetracker.domain.repository.RecurringBillRepository
import com.ubaydullayev.expensetracker.domain.repository.BudgetRepository
import com.ubaydullayev.expensetracker.domain.repository.SavingGoalRepository
import com.ubaydullayev.expensetracker.domain.repository.TransactionRepository
import com.ubaydullayev.expensetracker.utils.DateFormatter
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import com.ubaydullayev.expensetracker.utils.BudgetCalculator
import kotlinx.coroutines.flow.map
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Home ekranining holati: balans, tejash foizi, Safe to spend, Insight va ro'yxatlar.
 */
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val savingGoalRepository: SavingGoalRepository,
    private val budgetRepository: BudgetRepository,
    recurringBillRepository: RecurringBillRepository
) : ViewModel() {

    val budgets: StateFlow<List<Budget>> =
        budgetRepository.getAllBudgets()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentTransactions: StateFlow<List<Transaction>> =
        transactionRepository.getRecentTransactions(4)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList()
            )

    /** Faol takroriy to'lovlar (eng yaqini birinchi) va ularning oyiga jami. */
    val recurringPayments: StateFlow<RecurringSummary> =
        recurringBillRepository.getAll()
            .map { bills ->
                RecurringSummary(
                    upcoming = RecurringSchedule.upcoming(bills, System.currentTimeMillis()),
                    monthlyTotal = RecurringSchedule.monthlyTotal(bills)
                )
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = RecurringSummary()
            )

    val savingGoals: StateFlow<List<SavingGoal>> =
        savingGoalRepository.getAllGoals()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList()
            )

    /**
     * "Boshlash" kartasi qadamlari. null = ma'lumot hali yuklanmagan (karta ko'rsatilmaydi,
     * aks holda eski foydalanuvchida ham bir lahza "hammasi bajarilmagan" karta ko'rinardi).
     * Repository oqimlaridan to'g'ridan-to'g'ri: stateIn'dagi bo'sh boshlang'ich ro'yxatlar emas.
     */
    val gettingStarted: StateFlow<GettingStarted?> =
        combine(
            transactionRepository.getRecentTransactions(1),
            budgetRepository.getAllBudgets(),
            savingGoalRepository.getAllGoals()
        ) { transactions, budgetList, goals ->
            GettingStarted(
                hasTransaction = transactions.isNotEmpty(),
                hasBudget = budgetList.isNotEmpty(),
                hasGoal = goals.isNotEmpty()
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val balanceSummary: StateFlow<BalanceSummary> = run {
        val monthStart = DateFormatter.getCurrentMonthStart()

        combine(
            transactionRepository.getTotalBalance(),
            transactionRepository.getMonthlyIncome(monthStart),
            transactionRepository.getMonthlyExpense(monthStart)
        ) { totalBalance, monthlyIncome, monthlyExpense ->

            // Badge: balans shu oyda oy boshidagiga nisbatan qancha o'zgardi.
            // Avval oylik "sof"ni o'tgan oynikiga solishtirardi: oy boshida (hali xarajat yo'q) va
            // balans manfiy bo'lsa ham yashil "+100% this month" chiqardi.
            val monthNet = monthlyIncome - monthlyExpense
            val startOfMonthBalance = totalBalance - monthNet
            val trend = if (monthNet != 0.0 && startOfMonthBalance != 0.0) {
                (monthNet / abs(startOfMonthBalance)) * 100
            } else {
                null
            }
            BalanceSummary(
                totalBalance = totalBalance,
                monthlyIncome = monthlyIncome,
                monthlyExpense = monthlyExpense,
                trendPercent = trend
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BalanceSummary())

    val financialHealth: StateFlow<FinancialHealth> = balanceSummary
        .map { summary ->
            calculateFinancialHealth(summary.monthlyIncome, summary.monthlyExpense)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FinancialHealth())

    /** null -> karta yashiriladi (na budjet, na daromad bor). */
    val safeToSpend: StateFlow<SafeToSpend?> =
        combine(budgets, balanceSummary) { budgetList, summary ->
            calculateSafeToSpend(budgetList, summary)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** null -> karta yashiriladi (shu oy xarajat yo'q). */
    val insight: StateFlow<SpendingInsight?> =
        transactionRepository.getAllTransactions()
            .map { calculateInsight(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private fun calculateSafeToSpend(
        budgetList: List<Budget>,
        summary: BalanceSummary
    ): SafeToSpend? {
        val totalBudget = budgetList.sumOf { it.limitAmount }
        val basedOnBudget = totalBudget > 0.0
        val limit = if (basedOnBudget) totalBudget else summary.monthlyIncome
        if (limit <= 0.0) return null

        // Budjet bo'lsa: Budget ekranidagi bilan aynan bir xil raqam (budjetli kategoriyalar xarajati).
        // Budjet bo'lmasa: shu oygi daromad va barcha xarajatlar asosida.
        val spent =
            if (basedOnBudget) budgetList.sumOf { it.spentAmount } else summary.monthlyExpense
        val daysLeft = BudgetCalculator.daysLeftInMonth()
        val perDay = BudgetCalculator.dailyAllowance(limit, spent, daysLeft)

        return SafeToSpend(perDay, spent, limit, daysLeft, basedOnBudget)
    }

    private fun calculateInsight(transactions: List<Transaction>): SpendingInsight? {
        val monthStart = DateFormatter.getCurrentMonthStart()
        val (prevStart, prevEnd) = DateFormatter.getPreviousMonthRange()
        val expenses = transactions.filter { !it.isIncome }

        val current = expenses.filter { it.timestamp >= monthStart }
            .groupBy { it.category }.mapValues { (_, list) -> list.sumOf { it.amount } }
        if (current.isEmpty()) return null

        val previous = expenses.filter { it.timestamp in prevStart..prevEnd }
            .groupBy { it.category }.mapValues { (_, list) -> list.sumOf { it.amount } }

        // 1) O'tgan oyga nisbatan eng ko'p o'zgargan kategoriya (kamida 10%)
        val change = current.mapNotNull { (category, amount) ->
            val before = previous[category] ?: return@mapNotNull null
            if (before <= 0.0) return@mapNotNull null
            category to ((amount - before) / before) * 100
        }.filter { abs(it.second) >= 10 }.maxByOrNull { abs(it.second) }

        if (change != null) {
            val (category, percent) = change
            val p = abs(percent).roundToInt()
            val label = CategoryLabels.of(category)
            val text = if (percent > 0) AppText.get(R.string.insight_more, p, label)
            else AppText.get(R.string.insight_less, p, label)
            return SpendingInsight(text, AppText.get(R.string.insight_vs_month, previousMonthName()))
        }

        // 2) O'tgan oy bilan solishtirib bo'lmasa: eng katta xarajat kategoriyasi ulushi
        val total = current.values.sum()
        val (topCategory, topAmount) = current.maxByOrNull { it.value } ?: return null
        val share = ((topAmount / total) * 100).roundToInt()
        return SpendingInsight(
            AppText.get(R.string.insight_share, CategoryLabels.of(topCategory), share),
            AppText.get(R.string.insight_this_month)
        )
    }

    private fun previousMonthName(): String {
        val cal = Calendar.getInstance().apply { add(Calendar.MONTH, -1) }
        return java.text.SimpleDateFormat("LLLL", Locale.getDefault()).format(cal.time)
    }

    private fun calculateFinancialHealth(income: Double, expense: Double): FinancialHealth {
        if (income <= 0.0) {
            return FinancialHealth(
                score = 0,
                label = "No Data",
                message = "Add income to see your financial health."
            )
        }

        val savingsRate = ((income - expense) / income) * 100
        val score = savingsRate.coerceIn(0.0, 100.0).toInt()

        val label = when {
            score >= 20 -> "Excellent"
            score >= 10 -> "Good"
            score >= 0 -> "Needs Attention"
            else -> "Overspending"
        }

        val message = if (savingsRate >= 0) {
            "Great! You're saving ${score}% of income."
        } else {
            "You're spending more than you earn this month."
        }

        return FinancialHealth(score = score, label = label, message = message)
    }
}

/** Home "Upcoming payments" bo'limi uchun. */
data class RecurringSummary(
    val upcoming: List<UpcomingBill> = emptyList(),
    val monthlyTotal: Double = 0.0,
)
