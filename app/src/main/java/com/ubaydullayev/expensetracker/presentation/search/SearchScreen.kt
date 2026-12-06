package com.ubaydullayev.expensetracker.presentation.search

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.speech.RecognizerIntent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.FragmentNavigatorExtras
import androidx.navigation.fragment.findNavController
import com.google.android.material.transition.Hold
import com.ubaydullayev.expensetracker.presentation.common.FinaraMotion
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.ubaydullayev.expensetracker.R
import com.ubaydullayev.expensetracker.core.locale.AppLanguage
import com.ubaydullayev.expensetracker.adapter.transactionadapter.GroupedTransactionsAdapter
import com.ubaydullayev.expensetracker.data.local.database.AppDatabase
import com.ubaydullayev.expensetracker.data.local.prefs.RecentSearch
import com.ubaydullayev.expensetracker.data.local.prefs.RecentSearches
import com.ubaydullayev.expensetracker.data.repository.TransactionRepositoryImpl
import com.ubaydullayev.expensetracker.databinding.DialogSearchAmountBinding
import com.ubaydullayev.expensetracker.databinding.ItemSearchMerchantBinding
import com.ubaydullayev.expensetracker.databinding.ItemSearchRecentBinding
import com.ubaydullayev.expensetracker.databinding.ScreenSearchBinding
import com.ubaydullayev.expensetracker.domain.search.SearchFilters
import com.ubaydullayev.expensetracker.domain.search.SearchPeriod
import com.ubaydullayev.expensetracker.domain.search.SearchType
import com.ubaydullayev.expensetracker.domain.search.TopMerchant
import com.ubaydullayev.expensetracker.presentation.common.BaseViewModelFragment
import com.ubaydullayev.expensetracker.presentation.common.finaraChoiceChip
import com.ubaydullayev.expensetracker.utils.CategoryLabels
import com.ubaydullayev.expensetracker.utils.CategoryStyleProvider
import com.ubaydullayev.expensetracker.utils.CurrencyFormatter
import com.ubaydullayev.expensetracker.utils.TransactionCategory
import com.ubaydullayev.expensetracker.utils.formatAmount
import kotlinx.coroutines.launch

/**
 * Qidiruv ekrani (Figma: "Search - Redesign"). Transactions'dagi qidiruv maydonidan ochiladi.
 *
 * - Yozilganda: nomi, izohi, kategoriyasi yoki summasi bo'yicha barcha vaqt ichidan natija.
 * - Filtrlar: turi, sana, summa, kategoriya (har biri chipda, faolligi ko'rinib turadi).
 * - So'rov bo'lmaganda: so'nggi qidiruvlar, ko'p ishlatiladigan kategoriyalar, eng ko'p
 *   xarajat qilingan joylar - bosilsa, darhol qidiruvga aylanadi.
 * - Mikrofon: ovoz bilan qidirish (telefonda nutqni tanish xizmati bo'lsa).
 */
class SearchScreen :
    BaseViewModelFragment<ScreenSearchBinding, SearchViewModel>(SearchViewModel::class.java) {

    override val viewModelFactory: ViewModelProvider.Factory
        get() = SearchViewModel.Factory(
            TransactionRepositoryImpl(AppDatabase.getInstance(requireContext()).transactionDao()),
            RecentSearches.getInstance(requireContext())
        )

    private lateinit var resultsAdapter: GroupedTransactionsAdapter

    private val voiceInput = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
            ?.takeIf { it.isNotBlank() } ?: return@registerForActivityResult
        binding.etSearch.setText(spoken)
        binding.etSearch.setSelection(spoken.length)
        viewModel.rememberQuery()
    }

    override fun inflateBinding(inflater: LayoutInflater, container: ViewGroup?) =
        ScreenSearchBinding.inflate(inflater, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        setupSearchField(firstOpen = savedInstanceState == null)
        setupResults()
        binding.btnClearRecent.setOnClickListener { viewModel.clearRecent() }
        binding.btnResetFilters.setOnClickListener { viewModel.resetFilters() }
        observe()
    }

    // ==================== QIDIRUV MAYDONI ====================

    private fun setupSearchField(firstOpen: Boolean) {
        val field = binding.etSearch
        if (field.text.toString() != viewModel.query.value) field.setText(viewModel.query.value)
        field.doAfterTextChanged { text ->
            viewModel.setQuery(text?.toString().orEmpty())
            binding.btnClear.isVisible = !text.isNullOrEmpty()
        }
        binding.btnClear.isVisible = field.text.isNotEmpty()
        binding.btnClear.setOnClickListener { field.setText("") }
        field.setOnEditorActionListener { _, actionId, _ ->
            if (actionId != EditorInfo.IME_ACTION_SEARCH) return@setOnEditorActionListener false
            viewModel.rememberQuery()
            hideKeyboard()
            true
        }
        // Ekran ochilishi bilan yozishga tayyor (qidiruv uchun kelingan)
        if (firstOpen) {
            field.requestFocus()
            field.post { showKeyboard() }
        }

        val canListen = voiceIntent().resolveActivity(requireContext().packageManager) != null
        binding.btnVoice.isVisible = canListen
        binding.btnVoice.setOnClickListener { startVoiceSearch() }
    }

    private fun voiceIntent() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, AppLanguage.current().tag)
        putExtra(RecognizerIntent.EXTRA_PROMPT, getString(R.string.search_voice_prompt))
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
    }

    private fun startVoiceSearch() {
        try {
            voiceInput.launch(voiceIntent())
        } catch (e: ActivityNotFoundException) {
            binding.btnVoice.isVisible = false
        }
    }

    private fun showKeyboard() {
        val imm = requireContext().getSystemService(InputMethodManager::class.java)
        imm?.showSoftInput(binding.etSearch, InputMethodManager.SHOW_IMPLICIT)
    }

    private fun hideKeyboard() {
        val imm = requireContext().getSystemService(InputMethodManager::class.java)
        imm?.hideSoftInputFromWindow(binding.etSearch.windowToken, 0)
        binding.etSearch.clearFocus()
    }

    /** So'rovni boshqa joydan qo'yish (so'nggi qidiruv, do'kon nomi). */
    private fun search(text: String) {
        binding.etSearch.setText(text)
        binding.etSearch.setSelection(text.length)
        hideKeyboard()
    }

    // ==================== NATIJALAR ====================

    private fun setupResults() {
        resultsAdapter = GroupedTransactionsAdapter(emptyList()) { transactionId, row ->
            viewModel.rememberQuery()
            hideKeyboard()
            // Transactions ekranidagidek: qator Detail ekranga kengayadi, qidiruv joyida turadi
            exitTransition = Hold().apply { duration = FinaraMotion.CONTAINER_MS }
            reenterTransition = null
            findNavController().navigate(
                R.id.action_searchScreen_to_transactionDetailScreen,
                bundleOf("transactionId" to transactionId),
                null,
                FragmentNavigatorExtras(row to getString(R.string.transition_transaction_detail))
            )
        }
        binding.rvResults.layoutManager = LinearLayoutManager(requireContext())
        binding.rvResults.adapter = resultsAdapter
    }

    private fun observe() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.state.collect(::render) }
                launch { viewModel.filters.collect(::renderFilterChips) }
            }
        }
    }

    private fun render(state: SearchUiState) {
        if (!state.loaded) return
        val results = state.results
        val searching = results != null

        binding.sectionSuggestions.isVisible = !searching && state.hasTransactions
        binding.tvResultCount.isVisible = searching && state.resultCount > 0
        binding.rvResults.isVisible = searching && state.resultCount > 0
        if (searching) {
            binding.tvResultCount.text =
                resources.getQuantityString(R.plurals.search_results, state.resultCount, state.resultCount)
            resultsAdapter.updateData(results.orEmpty())
        } else {
            renderRecent(state.recent)
            renderCategories(state.popularCategories)
            renderMerchants(state.topMerchants)
        }

        // Bo'sh holat: hech narsa topilmadi yoki umuman tranzaksiya yo'q
        val nothingFound = searching && state.resultCount == 0
        val nothingYet = !state.hasTransactions
        binding.emptyState.isVisible = nothingFound || (nothingYet && !searching)
        if (nothingFound) {
            binding.tvEmptyTitle.setText(R.string.search_no_results_title)
            binding.tvEmptyText.setText(R.string.search_no_results_text)
            binding.btnResetFilters.isVisible = viewModel.filters.value.isActive
        } else if (nothingYet) {
            binding.tvEmptyTitle.setText(R.string.search_empty_title)
            binding.tvEmptyText.setText(R.string.search_empty_text)
            binding.btnResetFilters.isVisible = false
        }
    }

    private fun renderRecent(recent: List<RecentSearch>) {
        binding.sectionRecent.isVisible = recent.isNotEmpty()
        val container = binding.recentContainer
        container.removeAllViews()
        recent.forEachIndexed { index, item ->
            val row = ItemSearchRecentBinding.inflate(layoutInflater, container, false)
            row.tvQuery.text = item.query
            row.tvCount.text = resources.getQuantityString(R.plurals.search_results, item.resultCount, item.resultCount)
            row.row.setOnClickListener { search(item.query) }
            row.btnRemove.setOnClickListener { viewModel.removeRecent(item.query) }
            row.divider.isVisible = index < recent.lastIndex
            container.addView(row.root)
        }
    }

    private fun renderCategories(categories: List<String>) {
        binding.sectionCategories.isVisible = categories.isNotEmpty()
        val group = binding.categoryChips
        group.removeAllViews()
        categories.forEach { key ->
            val style = CategoryStyleProvider.getStyle(key)
            val chip = requireContext().finaraChoiceChip(CategoryLabels.of(requireContext(), key)).apply {
                isCheckable = false
                setChipIconResource(style.iconRes)
                chipIconTint = ColorStateList.valueOf(style.textColor)
                isChipIconVisible = true
                chipIconSize = resources.getDimension(R.dimen.search_chip_icon)
                chipMinHeight = resources.getDimension(R.dimen.search_chip_height)
                setOnClickListener { viewModel.setFilters(viewModel.filters.value.copy(category = key)) }
            }
            group.addView(chip)
        }
    }

    private fun renderMerchants(merchants: List<TopMerchant>) {
        binding.sectionMerchants.isVisible = merchants.isNotEmpty()
        val container = binding.merchantContainer
        container.removeAllViews()
        merchants.forEachIndexed { index, merchant ->
            val row = ItemSearchMerchantBinding.inflate(layoutInflater, container, false)
            val style = CategoryStyleProvider.getStyle(merchant.category)
            row.iconBg.backgroundTintList = ColorStateList.valueOf(style.iconBgColor)
            row.ivIcon.setImageResource(style.iconRes)
            row.ivIcon.imageTintList = ColorStateList.valueOf(style.textColor)
            row.tvName.text = merchant.name
            row.tvMeta.text = resources.getQuantityString(
                R.plurals.search_merchant_meta, merchant.count, merchant.count,
                CategoryLabels.of(requireContext(), merchant.category)
            )
            row.tvTotal.text = formatAmount(merchant.total)
            row.row.setOnClickListener { search(merchant.name) }
            row.divider.isVisible = index < merchants.lastIndex
            container.addView(row.root)
        }
    }

    // ==================== FILTRLAR ====================

    private fun renderFilterChips(filters: SearchFilters) {
        val group = binding.filterChips
        group.removeAllViews()
        group.addView(filterChip(typeLabel(filters.type), filters.type != SearchType.ALL, R.drawable.ic_tune, ::showTypeDialog))
        group.addView(filterChip(periodLabel(filters.period, R.string.search_date), filters.period != SearchPeriod.ALL_TIME, null, ::showPeriodDialog))
        group.addView(filterChip(amountLabel(filters), filters.minAmount != null || filters.maxAmount != null, null, ::showAmountDialog))
        group.addView(
            filterChip(
                filters.category?.let { CategoryLabels.of(requireContext(), it) } ?: getString(R.string.search_category),
                filters.category != null, null, ::showCategoryDialog
            )
        )
    }

    /** Filtr chipi: faol bo'lsa to'ldirilgan (brend rangi), o'ngda ochiluvchi strelka. */
    private fun filterChip(label: String, active: Boolean, icon: Int?, onClick: () -> Unit): Chip =
        requireContext().finaraChoiceChip(label).apply {
            isChecked = active
            // Bosilganda o'zi belgilanib/o'chib qolmasin: holat faqat filtrdan keladi
            setOnClickListener {
                isChecked = active
                onClick()
            }
            if (icon != null) {
                setChipIconResource(icon)
                chipIconTint = textColors
                isChipIconVisible = true
            }
            setCloseIconResource(R.drawable.ic_expand_more)
            closeIconTint = textColors
            isCloseIconVisible = true
            setOnCloseIconClickListener { onClick() }
        }

    private fun typeLabel(type: SearchType) = when (type) {
        SearchType.ALL -> getString(R.string.search_filters)
        SearchType.INCOME -> getString(R.string.search_chip_income)
        SearchType.EXPENSE -> getString(R.string.search_chip_expense)
    }

    private fun periodLabel(period: SearchPeriod, allLabel: Int = R.string.search_period_all) = getString(
        when (period) {
            SearchPeriod.ALL_TIME -> allLabel
            SearchPeriod.THIS_MONTH -> R.string.search_period_this_month
            SearchPeriod.LAST_MONTH -> R.string.search_period_last_month
            SearchPeriod.LAST_3_MONTHS -> R.string.search_period_3_months
            SearchPeriod.THIS_YEAR -> R.string.search_period_this_year
        }
    )

    private fun amountLabel(filters: SearchFilters): String {
        val min = filters.minAmount?.let(::formatAmount)
        val max = filters.maxAmount?.let(::formatAmount)
        return when {
            min != null && max != null -> getString(R.string.search_amount_range, min, max)
            min != null -> getString(R.string.search_amount_from, min)
            max != null -> getString(R.string.search_amount_to, max)
            else -> getString(R.string.search_amount)
        }
    }

    private fun showTypeDialog() {
        val types = SearchType.entries
        val labels = arrayOf(
            getString(R.string.search_type_all),
            getString(R.string.search_type_income),
            getString(R.string.search_type_expense),
        )
        val current = viewModel.filters.value
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.search_type_title)
            .setSingleChoiceItems(labels, types.indexOf(current.type)) { dialog, which ->
                viewModel.setFilters(viewModel.filters.value.copy(type = types[which]))
                dialog.dismiss()
            }
            .setNegativeButton(R.string.search_reset_filters) { _, _ -> viewModel.resetFilters() }
            .show()
    }

    private fun showPeriodDialog() {
        val periods = SearchPeriod.entries
        val labels = periods.map { periodLabel(it) }.toTypedArray()
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.search_date)
            .setSingleChoiceItems(labels, periods.indexOf(viewModel.filters.value.period)) { dialog, which ->
                viewModel.setFilters(viewModel.filters.value.copy(period = periods[which]))
                dialog.dismiss()
            }
            .show()
    }

    /** Summa ko'rinish valyutasida kiritiladi, bazadagi (home) valyutaga aylantirib saqlanadi. */
    private fun showAmountDialog() {
        val dialogBinding = DialogSearchAmountBinding.inflate(layoutInflater)
        val symbol = CurrencyFormatter.symbolOf(CurrencyFormatter.current)
        dialogBinding.tilMin.hint = getString(R.string.search_amount_min, symbol)
        dialogBinding.tilMax.hint = getString(R.string.search_amount_max, symbol)
        val filters = viewModel.filters.value
        filters.minAmount?.let { dialogBinding.etMin.setText(plain(CurrencyFormatter.fromHome(it))) }
        filters.maxAmount?.let { dialogBinding.etMax.setText(plain(CurrencyFormatter.fromHome(it))) }

        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.search_amount_title)
            .setView(dialogBinding.root)
            .setPositiveButton(R.string.search_apply) { _, _ ->
                val min = dialogBinding.etMin.text?.toString()?.replace(',', '.')?.toDoubleOrNull()
                val max = dialogBinding.etMax.text?.toString()?.replace(',', '.')?.toDoubleOrNull()
                // Teskari kiritilsa ham to'g'ri ishlasin: "dan" doim kichigi
                val (low, high) = if (min != null && max != null && min > max) max to min else min to max
                viewModel.setFilters(
                    viewModel.filters.value.copy(
                        minAmount = low?.let(CurrencyFormatter::toHome),
                        maxAmount = high?.let(CurrencyFormatter::toHome),
                    )
                )
            }
            .setNeutralButton(R.string.search_amount_clear) { _, _ ->
                viewModel.setFilters(viewModel.filters.value.copy(minAmount = null, maxAmount = null))
            }
            .setNegativeButton(R.string.common_cancel, null)
            .show()
    }

    private fun plain(value: Double): String =
        if (value % 1.0 == 0.0) value.toLong().toString() else "%.2f".format(java.util.Locale.US, value)

    private fun showCategoryDialog() {
        val keys = viewModel.state.value.popularCategories.let { popular ->
            // Tez-tez ishlatilganlari tepada, qolganlari ham tanlansin
            (popular + TransactionCategory.ALL).distinct()
        }
        val labels = (listOf(getString(R.string.search_category_all)) +
            keys.map { CategoryLabels.of(requireContext(), it) }).toTypedArray()
        val current = viewModel.filters.value.category
        val checked = if (current == null) 0 else keys.indexOfFirst { it.equals(current, true) } + 1
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.search_category)
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                viewModel.setFilters(viewModel.filters.value.copy(category = if (which == 0) null else keys[which - 1]))
                dialog.dismiss()
            }
            .show()
    }

    override fun onPause() {
        super.onPause()
        // Klaviatura keyingi ekranga ochiq holda o'tib ketmasin
        if (view != null) hideKeyboard()
    }
}
