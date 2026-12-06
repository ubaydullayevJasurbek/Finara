package com.ubaydullayev.expensetracker.presentation.setup

import com.ubaydullayev.expensetracker.utils.CurrencyFormatter

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.ubaydullayev.expensetracker.R
import com.ubaydullayev.expensetracker.core.locale.AppLanguage
import com.ubaydullayev.expensetracker.data.local.prefs.UserPreferences
import com.ubaydullayev.expensetracker.databinding.SheetSetupBinding
import com.ubaydullayev.expensetracker.domain.model.AppCurrency
import com.ubaydullayev.expensetracker.presentation.common.finaraChoiceChip

/**
 * Birinchi kirishda bir marta: til va valyuta. Yopib bo'lmaydi - "Davom etish" bosilganda
 * tanlov saqlanadi. Til o'zgarsa, ekran shu zahoti yangi tilda qayta chiziladi.
 *
 * Home ko'rsatadi ([showIfNeeded]); keyin ikkalasi ham Profile'dan o'zgartiriladi.
 */
class SetupSheet : BottomSheetDialogFragment() {

    private var _binding: SheetSetupBinding? = null
    private val binding get() = _binding!!

    private var language = AppLanguage.current()
    private lateinit var currency: String

    override fun getTheme(): Int = R.style.AppBottomSheetDialogTheme

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        isCancelable = false
        val prefs = UserPreferences.getInstance(requireContext())
        currency = savedInstanceState?.getString(KEY_CURRENCY)
            ?: if (prefs.hasChosenCurrency || requireArguments().getBoolean(ARG_HAS_DATA)) {
                // Ma'lumot kiritilgan bo'lsa, ko'rinib turgan valyutani o'zgartirmaymiz
                prefs.currencyCode.value
            } else {
                DEFAULT_CURRENCY
            }
        savedInstanceState?.getString(KEY_LANGUAGE)?.let { language = AppLanguage.fromTag(it) }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = SheetSetupBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        AppLanguage.entries.forEach { option ->
            val chip = requireContext().finaraChoiceChip(option.nativeName)
            binding.chipGroupLanguage.addView(chip)
            chip.isChecked = option == language
            chip.setOnCheckedChangeListener { _, checked -> if (checked) language = option }
        }

        SETUP_CURRENCIES.mapNotNull { code -> AppCurrency.ALL.firstOrNull { it.code == code } }.forEach { option ->
            val chip = requireContext().finaraChoiceChip("${option.code} · ${CurrencyFormatter.symbolOf(option)}")
            binding.chipGroupCurrency.addView(chip)
            chip.isChecked = option.code == currency
            chip.setOnCheckedChangeListener { _, checked -> if (checked) currency = option.code }
        }

        binding.btnSetupContinue.setOnClickListener { finish() }
    }

    override fun onStart() {
        super.onStart()
        (dialog as? BottomSheetDialog)?.behavior?.apply {
            skipCollapsed = true
            isDraggable = false
            state = BottomSheetBehavior.STATE_EXPANDED
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_LANGUAGE, language.tag)
        outState.putString(KEY_CURRENCY, currency)
    }

    private fun finish() {
        val prefs = UserPreferences.getInstance(requireContext())
        // Ma'lumot hali yo'q: summalar to'g'ridan-to'g'ri shu valyutada saqlanadi, kurs
        // o'zgarganda foydalanuvchining so'mdagi hisobi o'zgarib ketmaydi.
        if (!requireArguments().getBoolean(ARG_HAS_DATA)) prefs.setHomeCurrency(currency)
        prefs.setCurrencyCode(currency)
        prefs.setSetupDone()
        val changeLanguage = language != AppLanguage.current() || !AppLanguage.isChosen()
        dismiss()
        // Oxirida: til o'zgarsa Activity qayta yaratiladi
        if (changeLanguage) AppLanguage.apply(language)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val TAG = "SetupSheet"
        private const val ARG_HAS_DATA = "has_data"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_CURRENCY = "currency"

        /** Asosiy auditoriya O'zbekiston: yangi foydalanuvchi uchun so'm tanlangan turadi. */
        private const val DEFAULT_CURRENCY = "UZS"
        private val SETUP_CURRENCIES = listOf("UZS", "USD", "EUR", "RUB", "KZT")

        /**
         * Sozlash hali o'tilmagan bo'lsa ko'rsatadi.
         * @param hasData foydalanuvchida ma'lumot bor: valyuta hozirgisidan o'zgarmay tanlangan turadi.
         */
        fun showIfNeeded(host: androidx.fragment.app.Fragment, hasData: Boolean) {
            val prefs = UserPreferences.getInstance(host.requireContext())
            if (prefs.setupDone) return
            val fm = host.childFragmentManager
            if (fm.findFragmentByTag(TAG) != null || fm.isStateSaved) return
            SetupSheet().apply { arguments = bundleOf(ARG_HAS_DATA to hasData) }.show(fm, TAG)
        }
    }
}
