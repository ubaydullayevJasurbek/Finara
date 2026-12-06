package com.ubaydullayev.expensetracker.presentation.home

import com.ubaydullayev.expensetracker.domain.model.GoalPlan

import com.ubaydullayev.expensetracker.utils.CategoryLabels

import com.ubaydullayev.expensetracker.presentation.savinggoals.goalPlanText
import com.ubaydullayev.expensetracker.presentation.common.MotionMemory
import com.ubaydullayev.expensetracker.presentation.common.navigateToTab
import androidx.core.animation.doOnEnd
import android.view.animation.DecelerateInterpolator
import android.animation.ValueAnimator
import com.ubaydullayev.expensetracker.presentation.common.playEnterAnimationOnce
import android.annotation.SuppressLint
import android.content.res.ColorStateList
import android.graphics.Outline
import android.graphics.drawable.Drawable
import android.graphics.drawable.DrawableWrapper
import android.content.ActivityNotFoundException
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.os.bundleOf
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.CircularProgressIndicator
import com.ubaydullayev.expensetracker.core.receipt.ReceiptScanner
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.ubaydullayev.expensetracker.R
import com.ubaydullayev.expensetracker.adapter.budgetsadapter.BudgetsAdapter
import com.ubaydullayev.expensetracker.adapter.transactionadapter.TransactionsAdapter
import com.ubaydullayev.expensetracker.adapter.recurringadapter.RecurringPaymentsAdapter
import com.ubaydullayev.expensetracker.data.local.database.AppDatabase
import com.ubaydullayev.expensetracker.data.local.prefs.UserPreferences
import com.ubaydullayev.expensetracker.data.repository.BudgetRepositoryImpl
import com.ubaydullayev.expensetracker.data.repository.RecurringBillRepositoryImpl
import com.ubaydullayev.expensetracker.data.repository.SavingGoalRepositoryImpl
import com.ubaydullayev.expensetracker.data.repository.TransactionRepositoryImpl
import com.ubaydullayev.expensetracker.databinding.ItemGettingStartedStepBinding
import com.ubaydullayev.expensetracker.databinding.ScreenHomeBinding
import com.ubaydullayev.expensetracker.presentation.main.MainActivity
import com.ubaydullayev.expensetracker.presentation.setup.SetupSheet
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import kotlinx.coroutines.flow.combine
import com.ubaydullayev.expensetracker.domain.model.SavingGoal
import com.ubaydullayev.expensetracker.presentation.common.BaseViewModelFragment
import com.ubaydullayev.expensetracker.presentation.common.applySystemBarInsetsAsPadding
import com.ubaydullayev.expensetracker.utils.HorizontalSpaceDecoration
import com.ubaydullayev.expensetracker.utils.formatAmount
import kotlinx.coroutines.launch
import java.util.Calendar

class HomeScreen :
    BaseViewModelFragment<ScreenHomeBinding, HomeViewModel>(HomeViewModel::class.java) {

    // The bottom bar now lives in the activity shell (below this fragment) and consumes the
    // navigation-bar inset itself, so Home must not add that inset again or a gap appears above the bar.
    override val insetBottom: Boolean = false

    // Yashil hero status bar ostiga ham cho'ziladi: root'ga tepa inset qo'shilmaydi,
    // u faqat heroContainer'ning paddingTop'iga qo'shiladi (setupHeroInsets).
    // Fon to'q yashil bo'lgani uchun status bar ikonkalari oq.
    override val insetTop: Boolean = false
    override val lightStatusBars: Boolean = false

    override val viewModelFactory: ViewModelProvider.Factory
        get() {
            val database = AppDatabase.getInstance(requireContext())
            return HomeViewModelFactory(
                transactionRepository = TransactionRepositoryImpl(database.transactionDao()),
                savingGoalRepository = SavingGoalRepositoryImpl(database.savingGoalDao()),
                budgetRepository = BudgetRepositoryImpl(database.budgetDao()),
                recurringBillRepository = RecurringBillRepositoryImpl(database)
            )
        }

    private lateinit var transactionsAdapter: TransactionsAdapter
    private lateinit var recurringAdapter: RecurringPaymentsAdapter

    // ---------- Scan receipt ----------
    /** Kamera surati yoziladigan fayl (TakePicture natijasi faqat true/false qaytaradi). */
    private var pendingPhoto: Uri? = null

    private val takePhoto = registerForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val uri = pendingPhoto
        if (saved && uri != null) readReceipt(uri)
    }

    /** Galereya: Android 13+ da ruxsatsiz Photo Picker, eskilarida tizim tanlovchisi. */
    private val pickPhoto = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) readReceipt(uri)
    }
    private lateinit var budgetsAdapter: BudgetsAdapter

    // Ko'z tugmasi: summalarni yashirish. Oxirgi summary saqlanadi, toggle'da qayta chiziladi.
    private var isBalanceHidden = false
    private var lastSummary: BalanceSummary? = null

    override fun inflateBinding(inflater: LayoutInflater, container: ViewGroup?) =
        ScreenHomeBinding.inflate(inflater, container, false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Ekran birinchi marta yaratilganda Profile'dagi "Hide balance on start" sozlamasi olinadi.
        // Keyin ko'z tugmasidagi tanlov ekran qayta chizilganda ham saqlanadi.
        if (savedInstanceState == null) {
            isBalanceHidden = UserPreferences.getInstance(requireContext()).hideBalanceOnStart.value
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        isBalanceHidden = savedInstanceState?.getBoolean(KEY_BALANCE_HIDDEN) ?: isBalanceHidden
        setupHeroInsets()
        updateBalanceToggleIcon()
        binding.tvGreeting.setText(greetingRes())
        setupRecyclerViews()
        observeData()
        setupClickListeners()
        setupGettingStarted()
    }

    private fun setupRecyclerViews() {
        transactionsAdapter = TransactionsAdapter(emptyList())
        binding.rvRecentTransactions.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = transactionsAdapter
            isNestedScrollingEnabled = false
        }

        recurringAdapter = RecurringPaymentsAdapter { openRecurring() }
        binding.rvUpcomingBills.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = recurringAdapter
            isNestedScrollingEnabled = false
        }

        budgetsAdapter = BudgetsAdapter(emptyList())
        binding.budgetRecycler.apply {
            layoutManager =
                LinearLayoutManager(requireContext(), LinearLayoutManager.HORIZONTAL, false)
            adapter = budgetsAdapter
            isNestedScrollingEnabled = false
            addItemDecoration(HorizontalSpaceDecoration(12))
        }

        setupGoalCardClickListener()
    }


    private fun observeData() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle((Lifecycle.State.STARTED)) {
                launch {
                    viewModel.recentTransactions.collect { transactions ->
                        binding.sectionRecentTransactions.visibility =
                            if (transactions.isEmpty()) View.GONE else View.VISIBLE
                        transactionsAdapter.updateData(transactions)
                        binding.rvRecentTransactions.playEnterAnimationOnce(transactions.isNotEmpty(), "home_recent")
                    }
                }

                launch {
                    viewModel.recurringPayments.collect { summary ->
                        val payments = summary.upcoming
                        // Bo'lim doim ko'rinadi: bo'sh bo'lsa, qanday qo'shish haqida izoh
                        val isEmpty = payments.isEmpty()
                        upcomingEmpty = isEmpty
                        updateUpcomingVisibility()
                        binding.tvUpcomingEmpty.visibility = if (isEmpty) View.VISIBLE else View.GONE
                        binding.rvUpcomingBills.visibility = if (isEmpty) View.GONE else View.VISIBLE
                        recurringAdapter.updateData(payments.take(MAX_RECURRING_ON_HOME))
                        binding.rvUpcomingBills.playEnterAnimationOnce(payments.isNotEmpty(), "home_recurring")

                        // O'ngda: barcha takrorlanuvchi to'lovlarning oylik jami
                        binding.btnSeeUpcomingBills.visibility = if (isEmpty) View.GONE else View.VISIBLE
                        binding.btnSeeUpcomingBills.text = getString(
                            R.string.recurring_monthly_total,
                            formatAmount(summary.monthlyTotal)
                        )
                    }
                }
                launch {
                    viewModel.savingGoals.collect { savingGoals ->
                        val topGoal = savingGoals.firstOrNull()
                        binding.sectionSavingGoals.visibility =
                            if (topGoal == null) View.GONE else View.VISIBLE
                        if (topGoal != null) bindGoalCard(topGoal)
                    }
                }
                launch {
                    viewModel.budgets.collect { budgets ->
                        binding.sectionBudgets.visibility =
                            if (budgets.isEmpty()) View.GONE else View.VISIBLE
                        budgetsAdapter.updateData(budgets)
                    }
                }
                launch {
                    combine(
                        viewModel.gettingStarted,
                        UserPreferences.getInstance(requireContext()).gettingStartedHidden
                    ) { state, hidden -> state to hidden }
                        .collect { (state, hidden) -> bindGettingStarted(state, hidden) }
                }
                launch {
                    viewModel.balanceSummary.collect { summary ->
                        bindBalanceCard(summary)
                    }
                }
                launch {
                    viewModel.financialHealth.collect { health ->
                        bindFinancialHealth(health)
                    }
                }
                launch {
                    viewModel.safeToSpend.collect { bindSafeToSpend(it) }
                }
                launch {
                    viewModel.insight.collect { bindInsight(it) }
                }
                // Ism, initsiallar va valyuta Profile ekranidagi bilan bir manbadan.
                // Ism kirish paytida SessionManager tomonidan Firebase'dan olinadi.
                launch {
                    UserPreferences.getInstance(requireContext()).profile.collect { profile ->
                        binding.tvUserName.text = profile.displayName
                        binding.ivProfile.text = profile.initials
                    }
                }
                launch {
                    UserPreferences.getInstance(requireContext()).currencyCode.collect { code ->
                        binding.btnCurrency.text = code
                    }
                }
            }
        }
    }

    @SuppressLint("DefaultLocale", "SetTextI18n")
    private fun bindBalanceCard(summary: BalanceSummary) {
        val previousBalance = lastSummary?.totalBalance
        lastSummary = summary
        showBalance(previousBalance, summary.totalBalance)
        binding.tvIncome.text = maskedOr(formatAmount(summary.monthlyIncome))
        binding.tvExpense.text = maskedOr(formatAmount(summary.monthlyExpense))

        val trend = summary.trendPercent
        if (trend == null || trend.isNaN() || trend.isInfinite()) {
            // O'tgan oyda ma'lumot yo'q — "-100%" o'rniga badge'ni yashiramiz.
            // GONE: yangi hero'da badge'lar markazda, yonidagi "Saving" yorlig'i bo'sh joy qoldirmasin.
            binding.trendBadge.visibility = View.GONE
        } else {
            binding.trendBadge.visibility = View.VISIBLE
            val isUp = trend >= 0
            binding.ivTrendArrow.setImageResource(if (isUp) R.drawable.ic_arrow_up else R.drawable.ic_arrow_down)
            binding.ivTrendArrow.imageTintList = ColorStateList.valueOf(
                ContextCompat.getColor(
                    requireContext(),
                    if (isUp) R.color.income_green else R.color.expense_red
                )
            )
            val sign = if (isUp) "+" else ""
            binding.tvMonthlyChange.text = "$sign${String.format("%.1f", trend)}% this month"
        }
    }

    private fun maskedOr(amount: String): String = if (isBalanceHidden) BALANCE_MASK else amount

    /**
     * Balans o'zgarganda raqam eski qiymatdan yangisiga "sanab" boradi (ekran birinchi ochilganda
     * noldan). Summalar yashirilgan bo'lsa yoki qiymat o'zgarmagan bo'lsa - animatsiyasiz.
     */
    private fun showBalance(from: Double?, to: Double) {
        balanceAnimator?.cancel()
        // Noldan sanash faqat ilova ochilgandagi birinchi marta; tab almashganda darhol ko'rsatiladi
        val start = from ?: if (MotionMemory.firstTime("home_balance")) 0.0 else to
        if (isBalanceHidden || start == to) {
            binding.tvTotalBalance.text = maskedOr(formatAmount(to))
            return
        }
        balanceAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = BALANCE_COUNT_MS
            interpolator = DecelerateInterpolator()
            addUpdateListener { animator ->
                val value = start + (to - start) * (animator.animatedValue as Float)
                bindingOrNull()?.tvTotalBalance?.text = formatAmount(value)
            }
            doOnEnd { bindingOrNull()?.tvTotalBalance?.text = maskedOr(formatAmount(to)) }
            start()
        }
    }

    private var balanceAnimator: ValueAnimator? = null

    /** Animatsiya davomida ekran yopilsa, binding'ga murojaat qilmaymiz. */
    private fun bindingOrNull() = if (view != null) binding else null

    override fun onDestroyView() {
        balanceAnimator?.cancel()
        balanceAnimator = null
        super.onDestroyView()
    }

    private fun toggleBalanceVisibility() {
        isBalanceHidden = !isBalanceHidden
        updateBalanceToggleIcon()
        lastSummary?.let { bindBalanceCard(it) }
    }

    private fun updateBalanceToggleIcon() {
        binding.btnToggleBalance.setIconResource(
            if (isBalanceHidden) R.drawable.ic_eye_off else R.drawable.ic_eye
        )
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_BALANCE_HIDDEN, isBalanceHidden)
    }

    // Eski Financial Health kartasi olib tashlandi: score aslida tejash foizi,
    // shuning uchun u hero'dagi "Saving 24%" yorlig'ida ko'rsatiladi.
    private fun bindFinancialHealth(health: FinancialHealth) {
        val hasData = health.label != "No Data"
        binding.savingBadge.visibility = if (hasData) View.VISIBLE else View.GONE
        binding.tvSavingRate.text = getString(R.string.home_saving_rate, health.score)
    }

    private fun bindSafeToSpend(safe: SafeToSpend?) {
        binding.cardSafeToSpend.visibility = if (safe == null) View.GONE else View.VISIBLE
        // Karta hero ustiga 14dp chiqadi: ko'ringanda tugmalar ostida joy ochamiz, aks holda
        // hero pastida ortiqcha bo'sh joy qolmasin (yangi foydalanuvchida karta yo'q).
        binding.quickActionsContainer.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            bottomMargin = if (safe == null) 0 else resources.getDimensionPixelSize(R.dimen.home_safe_card_overlap_gap)
        }
        if (safe == null) return

        binding.tvSafeToSpend.text = getString(R.string.home_per_day, formatAmount(safe.perDay))
        binding.tvSafeStatus.setText(if (safe.isOverLimit) R.string.home_limit_reached else R.string.home_on_track)
        // Holat rangi: limit oshgan bo'lsa qizil, aks holda yashil (finara_colors.xml)
        binding.tvSafeStatus.setTextColor(
            ContextCompat.getColor(requireContext(), if (safe.isOverLimit) R.color.fin_error else R.color.fin_success)
        )
        binding.tvSafeStatus.backgroundTintList = ColorStateList.valueOf(
            ContextCompat.getColor(requireContext(), if (safe.isOverLimit) R.color.fin_error_tint else R.color.fin_success_tint)
        )
        binding.progressMonthlyBudget.setProgressCompat(safe.progressPercent, true)
        binding.tvSafeToSpendMeta.text = getString(
            if (safe.basedOnBudget) R.string.home_safe_meta_budget else R.string.home_safe_meta_income,
            formatAmount(safe.spent),
            formatAmount(safe.limit),
            resources.getQuantityString(R.plurals.home_days_left, safe.daysLeft, safe.daysLeft)
        )
    }

    private fun bindInsight(insight: SpendingInsight?) {
        binding.cardInsight.visibility = if (insight == null) View.GONE else View.VISIBLE
        if (insight == null) return
        binding.tvInsightText.text = insight.text
        binding.tvInsightPeriod.text = insight.period
        binding.btnInsightAction.setText(R.string.home_see_analytics)
    }

    private fun setupHeroInsets() {
        // Girih naqshi 448x448dp vektor. View foni o'zining "minimal o'lchami"ni beradi, shuning
        // uchun hero hech qachon 448dp dan past bo'lmasdi va tugmalar ostida ~90dp bo'sh joy
        // qolardi. Fonni o'lchamsiz qilamiz: hero endi faqat kontent + padding balandligida,
        // naqsh esa avvalgidek tepadan chiziladi va pastdan kesiladi.
        binding.heroContainer.background?.let { binding.heroContainer.background = SizelessDrawable(it) }

        // Girih naqshi hero'ning pastki yumaloq burchaklaridan chiqmasligi uchun kesamiz.
        // Tepasi ekran chetida, shuning uchun outline yuqoriga cho'zilgan: faqat pastki
        // burchaklar yumaloq bo'ladi (roundRect barcha Android versiyalarida kesa oladi).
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

    private fun greetingRes(): Int =
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> R.string.good_morning
            in 12..17 -> R.string.good_afternoon
            else -> R.string.good_evening
        }

    @SuppressLint("SetTextI18n")
    private fun bindGoalCard(goal: SavingGoal) {
        val cardBinding = binding.includeGoalCard
        cardBinding.tvGoalName.text = goal.title
        cardBinding.tvCategoryTag.text = CategoryLabels.of(requireContext(), goal.category)
        cardBinding.tvEstDate.text = cardBinding.root.context.goalPlanText(goal).first
        cardBinding.tvPriority.text = goal.priority
        cardBinding.tvTargetDate.text = GoalPlan.displayMonth(goal.targetDate)

        val percent = ((goal.currentAmount / goal.targetAmount) * 100).toInt()
        cardBinding.tvPercent.text = "$percent%"
        cardBinding.goalProgressRing.setProgressCompat(percent, true)

        cardBinding.tvSaved.text = formatAmount(goal.currentAmount)
        cardBinding.tvTargetAmount.text = "/ ${formatAmount(goal.targetAmount)}"

        val remaining = goal.targetAmount - goal.currentAmount
        cardBinding.tvToGo.text = "${formatAmount(remaining)} to go"

        val fillParams = cardBinding.goalProgressFill.layoutParams as ConstraintLayout.LayoutParams
        fillParams.matchConstraintPercentWidth = percent / 100f
        cardBinding.goalProgressFill.layoutParams = fillParams
    }


    private fun setupGoalCardClickListener() {
        // Kartaning o'ziga bosilganda -> to'liq Saving Goals screen'iga o'tish.
        // "See all" tugmasi listener'i setupClickListeners() ichida bir joyda beriladi.
        binding.includeGoalCard.root.setOnClickListener {
            findNavController().navigate(R.id.action_homeScreen_to_savingGoalsScreen)
        }
    }

    /** Kamera yoki galereya tanlovi. */
    private fun showReceiptSourceChooser() {
        val options = arrayOf(getString(R.string.receipt_source_camera), getString(R.string.receipt_source_gallery))
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.receipt_source_title)
            .setItems(options) { _, which -> if (which == 0) openCamera() else openGallery() }
            .show()
    }

    private fun openCamera() {
        val uri = ReceiptScanner.newPhotoUri(requireContext())
        pendingPhoto = uri
        try {
            takePhoto.launch(uri)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(requireContext(), R.string.receipt_no_camera, Toast.LENGTH_SHORT).show()
        }
    }

    private fun openGallery() {
        pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    /** Chekni o'qib, Add Transaction'ni to'ldirilgan holda ochadi. O'qib bo'lmasa - bo'sh forma. */
    private fun readReceipt(uri: Uri) {
        val progress = showReadingDialog()
        val appContext = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val data = try {
                ReceiptScanner.read(appContext, uri)
            } catch (e: Exception) {
                null
            }
            progress.dismiss()

            val message = when {
                data == null || data.isEmpty -> R.string.receipt_not_found
                data.amount == null || data.merchant == null -> R.string.receipt_partly_found
                else -> null
            }
            message?.let { Toast.makeText(appContext, it, Toast.LENGTH_LONG).show() }

            findNavController().navigate(
                R.id.action_homeScreen_to_addTransactionScreen,
                bundleOf(
                    "transactionType" to "Expense",
                    "receiptAmount" to (data?.amount?.toString() ?: ""),
                    "receiptMerchant" to (data?.merchant ?: ""),
                    "receiptDate" to (data?.date ?: -1L),
                )
            )
        }
    }

    private fun showReadingDialog(): androidx.appcompat.app.AlertDialog {
        val ctx = requireContext()
        val pad = (24 * resources.displayMetrics.density).toInt()
        val content = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(pad, pad, pad, pad)
            addView(CircularProgressIndicator(ctx).apply { isIndeterminate = true })
            addView(TextView(ctx).apply {
                setText(R.string.receipt_reading)
                setTextColor(ContextCompat.getColor(ctx, R.color.fin_navy))
                textSize = 15f
                setPadding(pad / 2 + pad / 4, 0, 0, 0)
            })
        }
        return MaterialAlertDialogBuilder(ctx)
            .setView(content)
            .setCancelable(false)
            .show()
    }

    private fun openRecurring() {
        findNavController().navigate(R.id.action_homeScreen_to_recurringScreen)
    }

    private fun setupClickListeners() {

        // Recent Transactions "See all"
        binding.root.findViewById<View>(R.id.tvSeeAllTransactions)?.setOnClickListener {
            findNavController().navigateToTab(R.id.transactionScreen)
        }
        // Budgets "See all"
        binding.btnSeeAllBudgets.setOnClickListener {
            findNavController().navigateToTab(R.id.budgetScreen)
        }

        // Balansni yashirish / ko'rsatish
        binding.btnToggleBalance.setOnClickListener { toggleBalanceVisibility() }

        // Profile avatar
        binding.ivProfile.setOnClickListener {
            findNavController().navigateToTab(R.id.profileScreen)
        }
        // Valyuta Profile ekranida o'zgartiriladi
        binding.btnCurrency.setOnClickListener {
            findNavController().navigateToTab(R.id.profileScreen)
        }
        // Quick Action — Add to goal (Add endi bottom bar'dagi "+" da)
        binding.btnScanReceipt.setOnClickListener { showReceiptSourceChooser() }

        // Pul qo'shish oynasi darhol ochiladi; maqsad bo'lmasa, u yerning o'zida yaratish taklif qilinadi
        binding.btnAddToGoal.setOnClickListener {
            findNavController().navigate(R.id.action_homeScreen_to_addMoneyToGoalScreen)
        }

        // Insight va daromad/xarajat bloki -> Analytics (joriy oy)
        binding.btnInsightAction.setOnClickListener {
            findNavController().navigate(R.id.action_homeScreen_to_analyticsScreen)
        }
        binding.incomeExpenseBox.setOnClickListener {
            findNavController().navigate(R.id.action_homeScreen_to_analyticsScreen)
        }

        // SavingGoals "See all"
        binding.btnSeeAllSavingGoals.setOnClickListener {
            findNavController().navigate(R.id.action_homeScreen_to_savingGoalsScreen)
        }

        // Upcoming payments: sarlavha, oylik jami va qatorlar -> Recurring payments ekrani
        binding.tvUpcomingBillsTitle.setOnClickListener { openRecurring() }
        binding.btnSeeUpcomingBills.setOnClickListener { openRecurring() }
        binding.tvUpcomingEmpty.setOnClickListener { openRecurring() }

        binding.btnNotification.setOnClickListener {
            findNavController().navigate(R.id.notificationsScreen)
        }
    }

    // ==================== BOSHLASH (yangi foydalanuvchi) ====================

    private var gettingStartedVisible = false
    private var upcomingEmpty = true

    private fun setupGettingStarted() {
        setupStep(
            binding.stepTransaction, R.drawable.ic_plus,
            R.string.start_step_transaction, R.string.start_step_transaction_sub
        ) { findNavController().navigate(R.id.action_homeScreen_to_addTransactionScreen) }
        setupStep(
            binding.stepBudget, R.drawable.ic_pie_chart,
            R.string.start_step_budget, R.string.start_step_budget_sub
        ) { findNavController().navigateToTab(R.id.budgetScreen) }
        setupStep(
            binding.stepGoal, R.drawable.ic_target,
            R.string.start_step_goal, R.string.start_step_goal_sub
        ) { findNavController().navigate(R.id.action_homeScreen_to_savingGoalsScreen) }

        binding.btnCloseGettingStarted.setOnClickListener {
            UserPreferences.getInstance(requireContext()).setGettingStartedHidden(true)
            Toast.makeText(requireContext(), R.string.start_hidden_toast, Toast.LENGTH_LONG).show()
        }
    }

    private fun setupStep(
        step: ItemGettingStartedStepBinding,
        icon: Int,
        title: Int,
        subtitle: Int,
        onClick: () -> Unit
    ) {
        step.root.tag = intArrayOf(icon, subtitle)
        step.ivStepIcon.setImageResource(icon)
        step.tvStepTitle.setText(title)
        step.tvStepSubtitle.setText(subtitle)
        step.root.setOnClickListener { onClick() }
    }

    private fun bindGettingStarted(state: GettingStarted?, hidden: Boolean) {
        // Biror narsa qo'shilgandan keyingina bildirishnoma ruxsati so'raladi: shunda
        // foydalanuvchi nima uchun kerakligini tushunadi (birinchi kirishdayoq emas).
        // Birinchi kirish: til va valyuta (bir marta). Ruxsat so'rovi sozlashdan keyin.
        if (state != null) SetupSheet.showIfNeeded(this, hasData = state.hasStarted)
        if (state?.hasStarted == true && UserPreferences.getInstance(requireContext()).setupDone) {
            (activity as? MainActivity)?.maybeAskNotificationPermission()
        }

        gettingStartedVisible = state != null && !hidden && !state.isComplete
        binding.cardGettingStarted.isVisible = gettingStartedVisible
        updateUpcomingVisibility()
        if (state == null || !gettingStartedVisible) return

        binding.tvGettingStartedProgress.text =
            getString(R.string.start_progress, state.doneCount, GettingStarted.TOTAL_STEPS)
        binding.progressGettingStarted.setProgressCompat(state.doneCount, true)
        bindStep(binding.stepTransaction, state.hasTransaction)
        bindStep(binding.stepBudget, state.hasBudget)
        bindStep(binding.stepGoal, state.hasGoal)
    }

    private fun bindStep(step: ItemGettingStartedStepBinding, done: Boolean) {
        val ctx = requireContext()
        step.stepIconBg.backgroundTintList = ColorStateList.valueOf(
            ContextCompat.getColor(ctx, if (done) R.color.fin_success_tint else R.color.fin_blue_tint)
        )
        val (icon, subtitle) = step.root.tag as IntArray
        step.ivStepIcon.setImageResource(if (done) R.drawable.ic_check else icon)
        step.ivStepIcon.imageTintList = ColorStateList.valueOf(
            ContextCompat.getColor(ctx, if (done) R.color.fin_success else R.color.fin_blue)
        )
        step.tvStepTitle.setTextColor(
            ContextCompat.getColor(ctx, if (done) R.color.fin_text_secondary else R.color.fin_navy)
        )
        step.tvStepSubtitle.setText(if (done) R.string.start_step_done else subtitle)
        step.ivStepChevron.isVisible = !done
        step.root.isClickable = !done
        step.root.isEnabled = !done
    }

    /**
     * Yangi foydalanuvchida "Upcoming payments" bo'sh izohi "Boshlash" kartasi bilan birga
     * ortiqcha: karta ko'rinib, to'lovlar yo'q bo'lsa, bo'limni yashiramiz.
     */
    private fun updateUpcomingVisibility() {
        binding.sectionUpcomingBills.isVisible = !(gettingStartedVisible && upcomingEmpty)
    }

    private companion object {
        const val KEY_BALANCE_HIDDEN = "home_balance_hidden"
        const val BALANCE_MASK = "••••••"
        const val MAX_RECURRING_ON_HOME = 4
        const val BALANCE_COUNT_MS = 700L
    }
}
/**
 * Ichidagi drawable'ni xuddi o'zidek chizadi, lekin view'ga o'z o'lchamini "majburlamaydi":
 * view balandligi faqat kontent va padding'dan hisoblanadi.
 */
private class SizelessDrawable(drawable: Drawable) : DrawableWrapper(drawable) {
    override fun getIntrinsicWidth(): Int = -1
    override fun getIntrinsicHeight(): Int = -1
    override fun getMinimumWidth(): Int = 0
    override fun getMinimumHeight(): Int = 0
}
