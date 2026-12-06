package com.ubaydullayev.expensetracker.presentation.addTransaction

import com.ubaydullayev.expensetracker.utils.CategoryLabels

import android.widget.Toast
import com.ubaydullayev.expensetracker.data.local.mapper.toEntity
import com.ubaydullayev.expensetracker.data.local.mapper.toDomainModel
import com.ubaydullayev.expensetracker.presentation.common.stretchButtons
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.icu.util.Calendar
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.DatePicker
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.navigation.fragment.navArgs
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.ubaydullayev.expensetracker.R
import com.ubaydullayev.expensetracker.data.local.database.AppDatabase
import com.ubaydullayev.expensetracker.data.repository.TransactionRepositoryImpl
import com.ubaydullayev.expensetracker.databinding.DialogAddMerchantBinding
import com.ubaydullayev.expensetracker.databinding.DialogAddNoteBinding
import com.ubaydullayev.expensetracker.databinding.ScreenAddTransactionBinding
import com.ubaydullayev.expensetracker.domain.model.RecurringBill
import com.ubaydullayev.expensetracker.domain.model.RecurringFrequency
import com.ubaydullayev.expensetracker.domain.model.RecurringSchedule
import com.ubaydullayev.expensetracker.domain.model.Transaction
import com.ubaydullayev.expensetracker.data.repository.RecurringBillRepositoryImpl
import com.ubaydullayev.expensetracker.presentation.common.finaraChoiceChip
import com.ubaydullayev.expensetracker.presentation.recurring.RecurringUi
import com.google.android.material.chip.Chip
import androidx.core.view.isVisible
import com.ubaydullayev.expensetracker.presentation.addTransaction.categorysheet.CategoryPickerSheet
import com.ubaydullayev.expensetracker.presentation.common.BaseFragment
import com.ubaydullayev.expensetracker.presentation.common.activityInsets
import com.ubaydullayev.expensetracker.presentation.common.applySystemBarInsetsAsPadding
import com.ubaydullayev.expensetracker.utils.CurrencyFormatter
import com.ubaydullayev.expensetracker.utils.DateFormatter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class AddTransactionScreen : BaseFragment<ScreenAddTransactionBinding>() {

    private val args: AddTransactionScreenArgs by navArgs()

    private var selectedType: String = "Expense"

    private var selectedTimestamp: Long = System.currentTimeMillis()

    private var enteredNote: String = ""

    /** Recurring yoqilgan xarajat qanchalik tez-tez takrorlanadi. */
    private var recurringFrequency = RecurringFrequency.MONTHLY

    /** Tahrirlash rejimi: Detail'dagi Edit tugmasidan ochilganda mavjud tranzaksiya id'si. */
    private val editingId: Long? get() = args.transactionId.takeIf { it > 0 }

    // The red header is a full-bleed hero that must draw behind the transparent status bar, so we
    // opt out of BaseFragment's default root inset padding (which would push the header down and
    // leave a white gap) and apply the insets to the right places ourselves in [applyEdgeToEdgeInsets].
    override val applySystemBarInsets: Boolean = false

    // White status-bar icons/time read correctly on the red header.
    override val lightStatusBars: Boolean = false

    override fun inflateBinding(inflater: LayoutInflater, container: ViewGroup?) =
        ScreenAddTransactionBinding.inflate(inflater, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        selectedType = args.transactionType
        binding.tvCurrencySymbol.text = CurrencyFormatter.current.symbol

        applyEdgeToEdgeInsets()
        setupTypeTabs()
        // "+" menyusidan Income tanlansa ham ekran Expense ko'rinishida ochilardi
        applyTypeSelection(args.transactionType)
        setupAmountInput()
        setupCloseButton()
        setupCategoryPicker()
        setupMerchantInput()
        setupDateTimePicker()

        updateDateTimeDisplay()
        setupNoteInput()
        setupAddTransactionButton()
        setupRecurringFrequency()

        // Ekran qayta yaratilganda (masalan burilishda) maydonlar allaqachon to'ldirilgan bo'ladi
        if (editingId != null && savedInstanceState == null) loadForEditing()
        if (editingId == null && savedInstanceState == null) applyReceipt()
    }

    /**
     * Home > Scan receipt: chekdan o'qilgan summa, do'kon va sana qo'yiladi, "Receipt" belgilanadi.
     * Shu do'konda avval xarajat bo'lgan bo'lsa, o'sha kategoriya taklif qilinadi.
     */
    private fun applyReceipt() {
        val amount = args.receiptAmount.toDoubleOrNull()
        val merchant = args.receiptMerchant.trim()
        val date = args.receiptDate
        if (amount == null && merchant.isEmpty() && date <= 0) return

        binding.switchReceipt.isChecked = true
        amount?.let {
            val text = if (it % 1.0 == 0.0) it.toLong().toString()
            else String.format(java.util.Locale.US, "%.2f", it)
            binding.etAmount.setText(text)
        }
        if (date > 0) {
            // Chekdagi kun + hozirgi vaqt (chekda soat har doim ham o'qilmaydi)
            val now = java.util.Calendar.getInstance()
            selectedTimestamp = java.util.Calendar.getInstance().apply {
                timeInMillis = date
                set(java.util.Calendar.HOUR_OF_DAY, now.get(java.util.Calendar.HOUR_OF_DAY))
                set(java.util.Calendar.MINUTE, now.get(java.util.Calendar.MINUTE))
            }.timeInMillis
            updateDateTimeDisplay()
        }
        if (merchant.isNotEmpty()) {
            binding.tvMerchantValue.text = merchant
            binding.tvMerchantValue.setTextColor(ContextCompat.getColor(requireContext(), R.color.fin_navy))
            val dao = AppDatabase.getInstance(requireContext()).transactionDao()
            viewLifecycleOwner.lifecycleScope.launch {
                dao.getLatestExpenseCategory(merchant)?.let { applyCategorySelection(it) }
            }
        }
    }

    /** Mavjud tranzaksiya ma'lumotlarini forma maydonlariga qo'yadi. */
    private fun loadForEditing() {
        val id = editingId ?: return
        val dao = AppDatabase.getInstance(requireContext()).transactionDao()
        viewLifecycleOwner.lifecycleScope.launch {
            val t = dao.getTransactionById(id)?.toDomainModel() ?: return@launch

            applyTypeSelection(if (t.isIncome) "Income" else "Expense")
            binding.tvScreenTitle.text = getString(R.string.edit_transaction_title)
            binding.btnAddTransaction.text = getString(R.string.edit_transaction_save)

            val amount = CurrencyFormatter.fromHome(t.amount)
            val amountText = if (amount % 1.0 == 0.0) amount.toLong().toString()
            else String.format(java.util.Locale.US, "%.2f", amount)
            binding.etAmount.setText(amountText)

            binding.tvMerchantValue.text = t.title
            binding.tvMerchantValue.setTextColor(ContextCompat.getColor(requireContext(), R.color.fin_navy))
            applyCategorySelection(t.category)

            selectedTimestamp = t.timestamp
            updateDateTimeDisplay()
            enteredNote = t.note
            updateNoteDisplay()
            binding.switchRecurring.isChecked = t.isRecurring
            // Shu to'lov ro'yxatda bo'lsa, uning davriyligi tanlanadi
            AppDatabase.getInstance(requireContext()).recurringBillDao()
                .findByTitleAndCategory(t.title.trim(), t.category)
                ?.let { selectFrequency(RecurringFrequency.from(it.frequency)) }
            binding.switchReceipt.isChecked = t.hasAttachment
        }
    }

    private fun applyEdgeToEdgeInsets() {
        val panel = binding.amountPanel
        val basePanelHeight = panel.layoutParams.height
        val basePanelContentTop = binding.panelContent.paddingTop

        fun applyTop(insets: WindowInsetsCompat) {
            val top = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            ).top
            panel.updateLayoutParams { height = basePanelHeight + top }
            binding.panelContent.updatePadding(top = basePanelContentTop + top)
        }

        ViewCompat.setOnApplyWindowInsetsListener(panel) { _, insets ->
            applyTop(insets)
            insets
        }
        // Birinchi kadrdanoq: ekran pastdan ko'tarilayotganda sarlavha status bar ostiga kirib,
        // keyin sakramasligi uchun.
        panel.activityInsets()?.let(::applyTop)

        // Keep the panel full-width (no side/top padding here) and only lift the scrollable content
        // above the navigation bar.
        binding.addTransactionScrollView.applySystemBarInsetsAsPadding(
            applyLeft = false,
            applyTop = false,
            applyRight = false,
            applyBottom = true,
        )
    }

    private fun setupAddTransactionButton() {
        binding.btnAddTransaction.setOnClickListener {
            validateAndSaveTransaction()
        }
    }

    private fun validateAndSaveTransaction() {
        //Summa tekshirish
        val amount = getEnteredAmount()

        if (amount <= 0.0) {
            binding.etAmount.error = getString(R.string.error_amount_invalid)
            shakeView(binding.amountRow)
            return
        }

        // 2. Merchant/title tekshiramiz
        val merchantName = binding.tvMerchantValue.text.toString()
        if (merchantName == getString(R.string.add_merchant)) {
            shakeView(binding.rowMerchant)
            return
        }

        // 3. Kategoriya tekshiramiz
        val categoryName = binding.tvCategoryValue.text.toString()
        if (categoryName == getString(R.string.select_category)) {
            shakeView(binding.rowCategory)
            return
        }

        val transaction = Transaction(
            id = editingId ?: 0,
            title = merchantName,
            category = categoryName,
            timestamp = selectedTimestamp,
            amount = CurrencyFormatter.toHome(amount),
            isIncome = selectedType == "Income",
            isRecurring = binding.switchRecurring.isChecked,
            hasAttachment = binding.switchReceipt.isChecked,
            note = enteredNote
        )
        saveTransaction(transaction)
    }

    private fun saveTransaction(transaction: Transaction) {
        val repository = TransactionRepositoryImpl(
            AppDatabase.getInstance(requireContext()).transactionDao()
        )
        val recurringRepository = RecurringBillRepositoryImpl(AppDatabase.getInstance(requireContext()))

        viewLifecycleOwner.lifecycleScope.launch {
            // Recurring xarajat: Recurring payments ro'yxatiga qo'shiladi yoki yangilanadi
            if (transaction.isRecurring && !transaction.isIncome) {
                val anchor = RecurringSchedule.dayOfMonth(transaction.timestamp)
                recurringRepository.upsertFromTransaction(
                    RecurringBill(
                        title = transaction.title.trim(),
                        category = transaction.category,
                        amount = transaction.amount,
                        frequency = recurringFrequency,
                        nextDue = RecurringSchedule.advance(transaction.timestamp, recurringFrequency, anchor),
                        anchorDay = anchor,
                    )
                )
            }
            if (editingId != null) {
                // Tahrirlash: o'sha yozuv yangilanadi va Detail ekranga qaytiladi
                AppDatabase.getInstance(requireContext()).transactionDao().update(transaction.toEntity())
                Toast.makeText(requireContext(), R.string.edit_transaction_saved, Toast.LENGTH_SHORT).show()
                findNavController().popBackStack()
            } else {
                repository.addTransaction(transaction)
                findNavController().popBackStack(R.id.homeScreen, false)
            }
        }
    }

    /** Weekly / Monthly / Yearly: faqat Recurring yoqilgan xarajatda ko'rinadi. */
    private fun setupRecurringFrequency() {
        val group = binding.chipGroupRecurringFrequency
        RecurringFrequency.entries.forEach { value ->
            val chip = requireContext().finaraChoiceChip(getString(RecurringUi.frequencyLabel(value)))
            chip.tag = value
            chip.setOnCheckedChangeListener { _, checked -> if (checked) recurringFrequency = value }
            group.addView(chip)
            if (value == recurringFrequency) chip.isChecked = true
        }
        binding.switchRecurring.setOnCheckedChangeListener { _, _ -> updateFrequencyVisibility() }
        updateFrequencyVisibility()
    }

    private fun selectFrequency(value: RecurringFrequency) {
        val group = binding.chipGroupRecurringFrequency
        for (i in 0 until group.childCount) {
            val chip = group.getChildAt(i) as Chip
            if (chip.tag == value) chip.isChecked = true
        }
    }

    private fun updateFrequencyVisibility() {
        binding.chipGroupRecurringFrequency.isVisible =
            binding.switchRecurring.isChecked && selectedType == "Expense"
    }

    private fun shakeView(view: View) {
        val shake =
            android.view.animation.AnimationUtils.loadAnimation(requireContext(), R.anim.shake)
        view.startAnimation(shake)
    }

    private fun setupNoteInput() {
        binding.rowNote.setOnClickListener {
            showNoteDialog()
        }
    }

    private fun showNoteDialog() {

        val dialogBinding = DialogAddNoteBinding.inflate(layoutInflater)
        dialogBinding.etNote.setText(enteredNote)

        val dialog =
            MaterialAlertDialogBuilder(requireContext(), R.style.RoundedMaterialDialog).setView(
                dialogBinding.root
            )
                .setPositiveButton(R.string.common_save, null)
                .setNegativeButton(R.string.common_cancel, null)
                .create()

        dialog.setOnShowListener {
            dialog.stretchButtons()
            val saveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)

            saveButton.setOnClickListener {
                enteredNote = dialogBinding.etNote.text.toString().trim()
                updateNoteDisplay()
                dialog.dismiss() // avval Save bosilganda oyna yopilmasdi
            }
        }
        dialog.show()
    }

    private fun updateNoteDisplay() {
        if (enteredNote.isEmpty()) {
            binding.tvNoteValue.text = getString(R.string.add_note_optional)
            binding.tvNoteValue.setTextColor(ContextCompat.getColor(requireContext(), R.color.fin_text_secondary))
        } else {
            binding.tvNoteValue.text = enteredNote
            binding.tvNoteValue.setTextColor(ContextCompat.getColor(requireContext(), R.color.fin_navy))
        }
    }

    private fun setupDateTimePicker() {
        binding.rowDateTime.setOnClickListener {
            showDatePicker()
        }
    }

    private fun showDatePicker() {
        val calendar = Calendar.getInstance().apply { timeInMillis = selectedTimestamp }

        val datePicker = DatePickerDialog(
            requireContext(),
            R.style.RoundedDatePickerTheme,
            { _, year, month, dayOfMonth ->
                calendar.set(Calendar.YEAR, year)
                calendar.set(Calendar.MONTH, month)
                calendar.set(Calendar.DAY_OF_MONTH, dayOfMonth)

                showTimePicker(calendar)
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        )
        datePicker.show()
    }

    private fun showTimePicker(calendar: Calendar) {
        val timePicker = TimePickerDialog(
            requireContext(),
            R.style.RoundedDatePickerTheme,
            { _, hourOfDay, minute ->
                calendar.set(Calendar.HOUR_OF_DAY, hourOfDay)
                calendar.set(Calendar.MINUTE, minute)

                selectedTimestamp = calendar.timeInMillis
                updateDateTimeDisplay()
            },
            calendar.get(Calendar.HOUR_OF_DAY),
            calendar.get(Calendar.MINUTE),
            false
        )
        timePicker.show()
    }

    private fun updateDateTimeDisplay() {
        binding.tvDateValue.text = DateFormatter.formatTransactionDate(selectedTimestamp)
    }

    private fun setupCategoryPicker() {
        binding.rowCategory.setOnClickListener {
            CategoryPickerSheet().show(childFragmentManager, "CategoryPickerSheet")
        }

        childFragmentManager.setFragmentResultListener(
            CategoryPickerSheet.REQUEST_KEY,
            viewLifecycleOwner
        ) { _, bundle ->

            val category = bundle.getString(CategoryPickerSheet.RESULT_CATEGORY)
                ?: return@setFragmentResultListener
            applyCategorySelection(category)
        }

    }

    private fun applyCategorySelection(category: String) {
        binding.tvCategoryValue.text = CategoryLabels.of(requireContext(), category)
        binding.tvCategoryValue.setTextColor(ContextCompat.getColor(requireContext(), R.color.fin_navy))

        val style = com.ubaydullayev.expensetracker.utils.CategoryStyleProvider.getStyle(category)
        val icon = binding.categoryIconBg.getChildAt(0) as android.widget.ImageView
        icon.setImageResource(style.iconRes)

        // Figma: kategoriya plitkasi doira emas, 13dp yumaloq kvadrat
        val bg = android.graphics.drawable.GradientDrawable()
        bg.shape = android.graphics.drawable.GradientDrawable.RECTANGLE
        bg.cornerRadius = 13f * resources.displayMetrics.density
        bg.setColor(style.iconBgColor)
        binding.categoryIconBg.background = bg
    }

    private fun setupTypeTabs() {
        binding.tabExpense.setOnClickListener { applyTypeSelection("Expense") }
        binding.tabIncome.setOnClickListener { applyTypeSelection("Income") }
        binding.tabTransfer.setOnClickListener { applyTypeSelection("Transfer") }
    }

    private fun applyTypeSelection(requested: String) {
        // Transfer hisoblar (hamyonlar) qo'shilguncha o'chirilgan: u xarajat bo'lib saqlanib, balansni
        // noto'g'ri kamaytirardi. Eski havola yoki argument bilan kelsa ham Expense ochiladi (P0 #1).
        val type = if (requested == "Transfer") "Expense" else requested
        selectedType = type // aks holda Income tab tanlansa ham tranzaksiya "Expense" bo'lib saqlanardi
        updateFrequencyVisibility()

        binding.tabExpense.background = null
        binding.tabIncome.background = null
        binding.tabTransfer.background = null

        binding.tabExpense.setTextColor(ContextCompat.getColor(requireContext(), R.color.white))
        binding.tabIncome.setTextColor(ContextCompat.getColor(requireContext(), R.color.white))
        binding.tabTransfer.setTextColor(ContextCompat.getColor(requireContext(), R.color.white))


        val selectedTab = when (type) {
            "Expense" -> binding.tabExpense
            "Income" -> binding.tabIncome
            else -> binding.tabTransfer
        }

        selectedTab.setBackgroundResource(R.drawable.bg_segment_selected)

        val selectedTextColor = when (type) {
            "Expense" -> R.color.fin_error
            "Income" -> R.color.fin_success
            else -> R.color.fin_blue
        }

        selectedTab.setTextColor(ContextCompat.getColor(requireContext(), selectedTextColor))

        // Panel har doim brend navy rangida (audit qarori #4: ilova bitta rangda). Tur endi
        // tanlangan tab matnining rangi bilan ko'rinadi: Expense qizil, Income yashil.
        binding.panelBg.setImageResource(R.drawable.bg_add_panel_transfer)


        binding.tvScreenTitle.text = if (editingId != null) getString(R.string.edit_transaction_title) else when (type) {
            "Expense" -> getString(R.string.new_expense)
            "Income" -> getString(R.string.new_income)
            else -> getString(R.string.new_transfer)
        }
    }

    private fun setupMerchantInput() {
        binding.rowMerchant.setOnClickListener {
            showMerchantDialog()
        }
    }

    private fun showMerchantDialog() {
        val dialogBinding = DialogAddMerchantBinding.inflate(layoutInflater)

        val dao = AppDatabase.getInstance(requireContext()).transactionDao()

        viewLifecycleOwner.lifecycleScope.launch {
            val merchants = dao.getDistinctMerchantNames().first()

            val autoCompleteAdapter = ArrayAdapter(
                requireContext(),
                android.R.layout.simple_dropdown_item_1line,
                merchants
            )

            dialogBinding.etMerchantName.setAdapter(autoCompleteAdapter)

            // Agar oldin kiritilgan qiymat bo'lsa, uni ko'rsatamiz
            val currentValue = binding.tvMerchantValue.text.toString()
            if (currentValue != getString(R.string.add_merchant)) {
                dialogBinding.etMerchantName.setText(currentValue, false)
            }

            val dialog = MaterialAlertDialogBuilder(
                requireContext(), R.style.RoundedMaterialDialog
            )
                .setView(dialogBinding.root)
                .setPositiveButton(R.string.common_save, null)
                .setNegativeButton(R.string.common_cancel, null)
                .create()

            dialog.setOnShowListener {
                dialog.stretchButtons()
                val saveButton =
                    dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)

                saveButton.setOnClickListener {
                    val name = dialogBinding.etMerchantName.text.toString().trim()
                    if (name.isEmpty()) {
                        dialogBinding.tilMerchantName.error = getString(R.string.error_merchant_required)
                    } else {
                        binding.tvMerchantValue.text = name
                        binding.tvMerchantValue.setTextColor(ContextCompat.getColor(requireContext(), R.color.fin_navy))
                        dialog.dismiss()
                    }
                }
            }

            dialog.show()
        }
    }

    private fun setupAmountInput() {

        binding.etAmount.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}

            override fun afterTextChanged(s: Editable?) {
                // Hozircha faqat raqam kiritishga ruxsat beramiz — maxsus formatlash keyinroq
            }
        })
    }

    private fun getEnteredAmount(): Double {
        val text = binding.etAmount.text.toString()
        return text.toDoubleOrNull() ?: 0.0
    }

    private fun setupCloseButton() {
        binding.btnClose.setOnClickListener {
            findNavController().popBackStack()
        }
    }
}