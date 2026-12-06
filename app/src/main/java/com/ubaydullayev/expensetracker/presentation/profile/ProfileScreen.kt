package com.ubaydullayev.expensetracker.presentation.profile

import com.ubaydullayev.expensetracker.core.security.AppLock

import com.ubaydullayev.expensetracker.utils.ExchangeRates

import com.ubaydullayev.expensetracker.utils.CurrencyFormatter

import com.ubaydullayev.expensetracker.presentation.common.showFinara
import com.ubaydullayev.expensetracker.presentation.common.stretchButtons
import com.ubaydullayev.expensetracker.presentation.common.tintPositiveDanger
import com.ubaydullayev.expensetracker.presentation.common.setFinaraTitle
import com.ubaydullayev.expensetracker.presentation.common.DialogTone
import android.content.ActivityNotFoundException
import android.content.DialogInterface
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Build
import android.provider.Settings
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.ImageViewCompat
import androidx.core.widget.doAfterTextChanged
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.firebase.Firebase
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.auth
import com.ubaydullayev.expensetracker.R
import com.ubaydullayev.expensetracker.core.locale.AppLanguage
import com.ubaydullayev.expensetracker.core.auth.GoogleSignInHelper
import com.ubaydullayev.expensetracker.core.auth.SessionManager
import com.ubaydullayev.expensetracker.core.notify.AlertSync
import com.ubaydullayev.expensetracker.core.notify.FinaraNotifier
import com.ubaydullayev.expensetracker.core.notify.ReminderScheduler
import com.ubaydullayev.expensetracker.data.backup.BackupSummary
import com.ubaydullayev.expensetracker.data.backup.BackupManager
import com.ubaydullayev.expensetracker.data.local.database.AppDatabase
import com.ubaydullayev.expensetracker.data.local.prefs.UserPreferences
import com.ubaydullayev.expensetracker.data.repository.SavingGoalRepositoryImpl
import com.ubaydullayev.expensetracker.data.repository.TransactionRepositoryImpl
import com.ubaydullayev.expensetracker.databinding.DialogConfirmPasswordBinding
import com.ubaydullayev.expensetracker.databinding.DialogEditProfileBinding
import com.ubaydullayev.expensetracker.databinding.ItemProfileRowBinding
import com.ubaydullayev.expensetracker.databinding.ScreenProfileBinding
import com.ubaydullayev.expensetracker.domain.model.AppCurrency
import com.ubaydullayev.expensetracker.presentation.common.BaseViewModelFragment
import com.ubaydullayev.expensetracker.presentation.profile.ProfileViewModel.ProfileEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ProfileScreen : BaseViewModelFragment<ScreenProfileBinding, ProfileViewModel>(
    ProfileViewModel::class.java
) {

    override val insetTop: Boolean = false          // och sarlavha status bar tagiga cho'ziladi
    override val lightStatusBars: Boolean = true    // och fon: status bar ikonkalari to'q

    override fun inflateBinding(inflater: LayoutInflater, container: ViewGroup?) =
        ScreenProfileBinding.inflate(inflater, container, false)

    override val viewModelFactory
        get() = AppDatabase.getInstance(requireContext()).let { db ->
            ProfileViewModelFactory(
                prefs = UserPreferences.getInstance(requireContext()),
                session = SessionManager.getInstance(requireContext()),
                transactionRepository = TransactionRepositoryImpl(db.transactionDao()),
                savingGoalRepository = SavingGoalRepositoryImpl(db.savingGoalDao()),
                backupManager = BackupManager(requireContext())
            )
        }

    private val googleHelper by lazy { GoogleSignInHelper(this, Firebase.auth) }

    /** Zaxira faylini qayerga saqlashni foydalanuvchi tanlaydi (telefon, Drive...). */
    /** Android 13+: bildirishnoma ruxsati. Rad etilsa - telefon sozlamalariga yo'l ko'rsatiladi. */
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                viewLifecycleOwner.lifecycleScope.launch { AlertSync.run(requireContext()) }
            } else {
                showNotificationsBlocked()
            }
        }

    private val createBackupFile =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            uri?.let { viewModel.backupTo(it) }
        }

    /** Ba'zi joylar (masalan Drive) JSON'ni boshqa turda ko'rsatadi, shuning uchun bir nechta tur. */
    private val openBackupFile =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let { viewModel.readBackup(it) }
        }

    /** Ikonka foni va rangi: oddiy qatorlar ko'k, xavfli amallar to'q sariq yoki qizil. */
    private enum class RowTone(@ColorRes val bg: Int, @ColorRes val tint: Int, @ColorRes val title: Int) {
        DEFAULT(R.color.fin_blue_tint, R.color.fin_blue, R.color.fin_navy),
        WARNING(R.color.fin_orange_tint, R.color.fin_orange_text, R.color.fin_navy),
        DANGER(R.color.fin_error_tint, R.color.fin_error, R.color.fin_error)
    }

    private enum class Trailing { CHEVRON, SWITCH, NONE }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupHeaderInset()
        setupRows()
        setupActions()
        observeState()
        observeEvents()
    }

    // ---------- Sozlash ----------

    private fun setupHeaderInset() {
        val header = binding.profileHeader
        val baseTop = header.paddingTop
        ViewCompat.setOnApplyWindowInsetsListener(header) { v, insets ->
            val top = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
            v.setPadding(v.paddingLeft, baseTop + top, v.paddingRight, v.paddingBottom)
            insets
        }
        ViewCompat.requestApplyInsets(header)
    }

    private fun setupRows() = with(binding) {
        rowLanguage.setup(R.drawable.ic_language, R.string.profile_language)
        rowLanguage.tvRowValue.visibility = View.VISIBLE
        rowLanguage.tvRowValue.text = AppLanguage.current().nativeName
        rowCurrency.setup(R.drawable.ic_currency, R.string.profile_currency)
        rowHideBalance.setup(
            R.drawable.ic_eye_off, R.string.profile_hide_balance,
            subtitle = R.string.profile_hide_balance_sub, trailing = Trailing.SWITCH
        )
        rowAppLock.setup(
            R.drawable.ic_shield, R.string.profile_app_lock,
            subtitle = R.string.profile_app_lock_sub, trailing = Trailing.SWITCH
        )
        rowSpendingAlerts.setup(
            R.drawable.ic_notifications, R.string.profile_spending_alerts,
            subtitle = R.string.profile_spending_alerts_sub, trailing = Trailing.SWITCH
        )
        rowDailyReminder.setup(
            R.drawable.ic_clock, R.string.profile_daily_reminder,
            subtitle = R.string.profile_daily_reminder_sub, trailing = Trailing.SWITCH
        )
        rowBackup.setup(R.drawable.ic_backup, R.string.profile_backup, R.string.profile_backup_sub)
        rowRestore.setup(R.drawable.ic_restore, R.string.profile_restore, R.string.profile_restore_sub)
        rowExport.setup(R.drawable.ic_download, R.string.profile_export, R.string.profile_export_sub)
        rowReset.setup(
            R.drawable.ic_refresh, R.string.profile_reset, R.string.profile_reset_sub,
            tone = RowTone.WARNING
        )
        rowSupport.setup(R.drawable.ic_mail, R.string.profile_support, R.string.profile_support_sub)
        rowPrivacy.setup(R.drawable.ic_shield, R.string.profile_privacy)
        rowAbout.setup(R.drawable.ic_info, R.string.profile_about, trailing = Trailing.NONE)
        rowAbout.tvRowValue.visibility = View.VISIBLE
        rowAbout.tvRowValue.text = getString(R.string.profile_version_short, appVersion())
        rowSignOut.setup(R.drawable.ic_logout, R.string.profile_sign_out, trailing = Trailing.NONE)
        rowDeleteAccount.setup(
            R.drawable.ic_delete, R.string.profile_delete_account,
            tone = RowTone.DANGER, trailing = Trailing.NONE
        )
    }

    private fun ItemProfileRowBinding.setup(
        @DrawableRes icon: Int,
        @StringRes title: Int,
        @StringRes subtitle: Int? = null,
        tone: RowTone = RowTone.DEFAULT,
        trailing: Trailing = Trailing.CHEVRON
    ) {
        val context = root.context
        ivRowIcon.setImageResource(icon)
        ImageViewCompat.setImageTintList(
            ivRowIcon, ColorStateList.valueOf(ContextCompat.getColor(context, tone.tint))
        )
        cardRowIcon.setCardBackgroundColor(ContextCompat.getColor(context, tone.bg))
        tvRowTitle.setText(title)
        tvRowTitle.setTextColor(ContextCompat.getColor(context, tone.title))
        tvRowSubtitle.visibility = if (subtitle != null) View.VISIBLE else View.GONE
        subtitle?.let { tvRowSubtitle.setText(it) }
        switchRow.visibility = if (trailing == Trailing.SWITCH) View.VISIBLE else View.GONE
        // Barcha qatorlardagi switch'ning id'si bir xil (switchRow). Ekran qayta tiklanganda Android
        // ularning holatini id bo'yicha tiklaydi va bittasining holati (masalan "Hide balance" o'chiq)
        // qolganlariga yozilib, listener orqali sozlamani o'chirib yuborardi. Holat ViewModel'dan keladi.
        switchRow.isSaveEnabled = false
        ivChevron.visibility = if (trailing == Trailing.CHEVRON) View.VISIBLE else View.GONE
    }

    private fun setupActions() = with(binding) {
        btnEditProfile.setOnClickListener { showEditNameDialog() }

        rowLanguage.root.setOnClickListener { showLanguageDialog() }
        rowCurrency.root.setOnClickListener { showCurrencyDialog() }
        rowHideBalance.root.setOnClickListener { rowHideBalance.switchRow.toggle() }
        rowHideBalance.switchRow.setOnCheckedChangeListener { _, checked ->
            viewModel.setHideBalanceOnStart(checked)
        }

        rowAppLock.root.setOnClickListener { rowAppLock.switchRow.toggle() }
        rowAppLock.switchRow.setOnCheckedChangeListener { _, checked -> onAppLockToggled(checked) }

        rowSpendingAlerts.root.setOnClickListener { rowSpendingAlerts.switchRow.toggle() }
        // render() ham switch'ni o'rnatadi: holat bilan bir xil bo'lsa - bu foydalanuvchi emas
        rowSpendingAlerts.switchRow.setOnCheckedChangeListener { _, checked ->
            if (checked == viewModel.uiState.value.spendingAlerts) return@setOnCheckedChangeListener
            viewModel.setSpendingAlerts(checked)
            onNotificationSettingChanged(checked)
            if (checked) viewLifecycleOwner.lifecycleScope.launch { AlertSync.run(requireContext()) }
        }
        rowDailyReminder.root.setOnClickListener { rowDailyReminder.switchRow.toggle() }
        rowDailyReminder.switchRow.setOnCheckedChangeListener { _, checked ->
            if (checked == viewModel.uiState.value.dailyReminder) return@setOnCheckedChangeListener
            viewModel.setDailyReminder(checked)
            onNotificationSettingChanged(checked)
        }

        rowBackup.root.setOnClickListener {
            val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            createBackupFile.launch("finara-backup-$date.json")
        }
        rowRestore.root.setOnClickListener {
            openBackupFile.launch(arrayOf("application/json", "application/octet-stream", "text/*"))
        }
        rowExport.root.setOnClickListener { viewModel.exportData() }
        rowReset.root.setOnClickListener { confirmResetData() }
        rowSupport.root.setOnClickListener { sendSupportEmail() }
        rowPrivacy.root.setOnClickListener { openUrl(PRIVACY_POLICY_URL) }
        rowAbout.root.setOnClickListener { showAboutDialog() }
        rowSignOut.root.setOnClickListener { confirmSignOut() }
        rowDeleteAccount.root.setOnClickListener { confirmDeleteAccount() }
    }

    // ---------- Holat ----------

    private fun observeState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state -> render(state) }
            }
        }
    }

    private fun render(state: ProfileUiState) = with(binding) {
        tvInitials.text = state.initials
        tvName.text = state.name
        tvEmail.text = state.email
        tvEmail.visibility = if (state.email.isEmpty()) View.GONE else View.VISIBLE

        tvStatTransactions.text = state.transactionCount?.toString() ?: DASH
        tvStatGoals.text = state.goalCount?.toString() ?: DASH
        tvStatSince.text = state.memberSince ?: DASH

        val currency = AppCurrency.fromCode(state.currencyCode)
        rowCurrency.tvRowValue.visibility = View.VISIBLE
        rowCurrency.tvRowValue.text = getString(R.string.profile_currency_value, currency.code, CurrencyFormatter.symbolOf(currency))
        bindCurrencyRate(currency)

        val lockOn = UserPreferences.getInstance(requireContext()).appLockEnabled.value
        if (rowAppLock.switchRow.isChecked != lockOn) rowAppLock.switchRow.isChecked = lockOn

        if (rowHideBalance.switchRow.isChecked != state.hideBalanceOnStart) {
            rowHideBalance.switchRow.isChecked = state.hideBalanceOnStart
        }

        if (rowSpendingAlerts.switchRow.isChecked != state.spendingAlerts) {
            rowSpendingAlerts.switchRow.isChecked = state.spendingAlerts
        }
        if (rowDailyReminder.switchRow.isChecked != state.dailyReminder) {
            rowDailyReminder.switchRow.isChecked = state.dailyReminder
        }

        progressBusy.visibility = if (state.busy) View.VISIBLE else View.GONE
        listOf(rowBackup, rowRestore, rowReset, rowSignOut, rowDeleteAccount).forEach {
            it.root.isEnabled = !state.busy
            it.root.alpha = if (state.busy) 0.5f else 1f
        }
    }

    private fun observeEvents() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.events.collect { event ->
                    when (event) {
                        ProfileEvent.ExportEmpty -> toast(R.string.profile_export_empty)
                        is ProfileEvent.ExportReady -> shareCsv(event.csv)
                        ProfileEvent.DataReset -> toast(R.string.profile_reset_done)
                        ProfileEvent.SignedOut -> goToLogin()
                        ProfileEvent.AccountDeleted -> {
                            toast(R.string.profile_delete_done)
                            goToLogin()
                        }
                        ProfileEvent.BackupSaved -> toast(R.string.profile_backup_saved)
                        is ProfileEvent.RestorePreview -> confirmRestore(event.summary)
                        ProfileEvent.RestoreDone -> toast(R.string.profile_restore_done)
                        is ProfileEvent.Error -> toast(event.messageRes)
                    }
                }
            }
        }
    }

    private fun goToLogin() {
        val navController = findNavController()
        if (navController.currentDestination?.id == R.id.profileScreen) {
            navController.navigate(R.id.action_global_loginScreen)
        }
    }

    // ---------- Dialoglar ----------

    private fun showEditNameDialog() {
        val dialogBinding = DialogEditProfileBinding.inflate(layoutInflater)
        dialogBinding.etName.setText(viewModel.uiState.value.name)
        dialogBinding.etName.doAfterTextChanged { dialogBinding.tilName.error = null }

        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setFinaraTitle(R.string.profile_edit_title, R.drawable.ic_person)
            .setView(dialogBinding.root)
            .setNegativeButton(R.string.profile_cancel, null)
            .setPositiveButton(R.string.profile_save, null)
            .create()

        dialog.setOnShowListener {
            dialog.stretchButtons()
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                if (viewModel.updateName(dialogBinding.etName.text.toString())) {
                    dialog.dismiss()
                } else {
                    dialogBinding.tilName.error = getString(R.string.profile_name_required)
                }
            }
        }
        dialog.show()
    }

    /**
     * Valyuta qatori ostida kurs: "1 USD = 12 084,47 soʻm · MB kursi, 05.12.2026".
     * So'mning o'zi tanlangan bo'lsa ko'rsatilmaydi.
     */
    private fun bindCurrencyRate(currency: AppCurrency) {
        val subtitle = binding.rowCurrency.tvRowSubtitle
        val rate = ExchangeRates.rateInUzs(currency.code)
        if (currency.code == "UZS" || rate == null) {
            subtitle.visibility = View.GONE
            return
        }
        val number = java.text.NumberFormat.getNumberInstance(java.util.Locale.getDefault()).apply {
            maximumFractionDigits = 2
        }.format(rate)
        val uzs = "$number ${CurrencyFormatter.symbolOf(AppCurrency.fromCode("UZS"))}"
        val date = ExchangeRates.date
        subtitle.text = if (date != null) getString(R.string.profile_currency_rate, currency.code, uzs, date)
        else getString(R.string.profile_currency_rate_approx, currency.code, uzs)
        subtitle.visibility = View.VISIBLE
    }

    /**
     * Qulfni yoqishdan oldin bir marta tasdiqlatamiz: foydalanuvchi o'zini qulflab qo'ymasin
     * va telefonda ekran qulfi borligiga ishonch hosil qilamiz.
     */
    private fun onAppLockToggled(checked: Boolean) {
        val prefs = UserPreferences.getInstance(requireContext())
        if (checked == prefs.appLockEnabled.value) return
        if (!checked) {
            prefs.setAppLockEnabled(false)
            return
        }
        if (!AppLock.isAvailable(requireContext())) {
            binding.rowAppLock.switchRow.isChecked = false
            Toast.makeText(requireContext(), R.string.profile_app_lock_unavailable, Toast.LENGTH_LONG).show()
            return
        }
        AppLock.authenticate(
            activity = requireActivity(),
            title = getString(R.string.profile_app_lock),
            subtitle = getString(R.string.lock_subtitle),
            onSuccess = {
                prefs.setAppLockEnabled(true)
                AppLock.markUnlocked()
            },
            onFailure = { if (view != null) binding.rowAppLock.switchRow.isChecked = false }
        )
    }

    private fun showLanguageDialog() {
        val languages = AppLanguage.entries
        val labels = languages.map { it.nativeName }.toTypedArray()
        val checked = languages.indexOf(AppLanguage.current())

        MaterialAlertDialogBuilder(requireContext())
            .setFinaraTitle(R.string.profile_language, R.drawable.ic_language)
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                dialog.dismiss()
                // Ekran shu zahoti tanlangan tilda qayta chiziladi
                if (which != checked) AppLanguage.apply(languages[which])
            }
            .setNegativeButton(R.string.profile_cancel, null)
            .showFinara()
    }

    private fun showCurrencyDialog() {
        val currencies = AppCurrency.ALL
        val labels = currencies.map { "${currencyName(it.code, it.name)} (${CurrencyFormatter.symbolOf(it)})" }.toTypedArray()
        val checked = currencies.indexOfFirst { it.code == viewModel.uiState.value.currencyCode }

        MaterialAlertDialogBuilder(requireContext())
            .setFinaraTitle(R.string.profile_currency, R.drawable.ic_currency)
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                viewModel.setCurrency(currencies[which].code)
                dialog.dismiss()
            }
            .setNegativeButton(R.string.profile_cancel, null)
            .showFinara()
    }

    private fun currencyName(code: String, fallback: String): String = when (code) {
        "USD" -> getString(R.string.currency_usd)
        "EUR" -> getString(R.string.currency_eur)
        "GBP" -> getString(R.string.currency_gbp)
        "UZS" -> getString(R.string.currency_uzs)
        "RUB" -> getString(R.string.currency_rub)
        "KZT" -> getString(R.string.currency_kzt)
        "TRY" -> getString(R.string.currency_try)
        else -> fallback
    }

    private fun showAboutDialog() {
        MaterialAlertDialogBuilder(requireContext())
            .setFinaraTitle(getString(R.string.app_name), R.drawable.ic_info)
            .setMessage(getString(R.string.profile_about_message, appVersion()))
            .setPositiveButton(R.string.profile_ok, null)
            .showFinara()
    }

    private fun confirmSignOut() {
        MaterialAlertDialogBuilder(requireContext())
            .setFinaraTitle(R.string.profile_sign_out_title, R.drawable.ic_logout)
            .setMessage(R.string.profile_sign_out_message)
            .setNegativeButton(R.string.profile_cancel, null)
            .setPositiveButton(R.string.profile_sign_out) { _, _ -> viewModel.signOut() }
            .showFinara()
    }

    private fun confirmResetData() {
        MaterialAlertDialogBuilder(requireContext())
            .setFinaraTitle(R.string.profile_reset_title, R.drawable.ic_refresh, DialogTone.WARNING)
            .setMessage(R.string.profile_reset_message)
            .setNegativeButton(R.string.profile_cancel, null)
            .setPositiveButton(R.string.profile_reset_confirm) { _, _ -> viewModel.resetAppData() }
            .showFinara()
            .tintPositiveDanger()
    }

    /** Fayl o'qilgan: nima tiklanishini ko'rsatib, almashtirishni tasdiqlatamiz. */
    private fun confirmRestore(summary: BackupSummary) {
        val res = resources
        val date = if (summary.createdAt > 0) {
            SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), "MMMdyyyyHHmm"), Locale.getDefault()).format(Date(summary.createdAt))
        } else {
            DASH
        }
        val message = getString(
            R.string.profile_restore_message,
            date,
            res.getQuantityString(R.plurals.profile_count_transactions, summary.transactions, summary.transactions),
            res.getQuantityString(R.plurals.profile_count_goals, summary.savingGoals, summary.savingGoals),
            res.getQuantityString(R.plurals.profile_count_budgets, summary.budgets, summary.budgets)
        )
        MaterialAlertDialogBuilder(requireContext())
            .setFinaraTitle(R.string.profile_restore_title, R.drawable.ic_restore, DialogTone.WARNING)
            .setMessage(message)
            .setNegativeButton(R.string.profile_cancel) { _, _ -> viewModel.cancelRestore() }
            .setPositiveButton(R.string.profile_restore_confirm) { _, _ -> viewModel.confirmRestore() }
            .setOnCancelListener { viewModel.cancelRestore() }
            .showFinara()
            .tintPositiveDanger()
    }

    /** 1-qadam: ogohlantirish. 2-qadam: shaxsni tasdiqlash (parol yoki Google). */
    private fun confirmDeleteAccount() {
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setFinaraTitle(R.string.profile_delete_title, R.drawable.ic_delete, DialogTone.DANGER)
            .setMessage(R.string.profile_delete_message)
            .setNegativeButton(R.string.profile_cancel, null)
            .setPositiveButton(R.string.profile_delete_confirm) { _, _ ->
                if (viewModel.isGoogleAccount()) reauthenticateWithGoogle() else askPassword()
            }
            .showFinara()
        dialog.tintPositiveDanger()
    }

    private fun askPassword() {
        val dialogBinding = DialogConfirmPasswordBinding.inflate(layoutInflater)
        dialogBinding.etPassword.doAfterTextChanged { dialogBinding.tilPassword.error = null }

        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setFinaraTitle(R.string.profile_delete_password_title, R.drawable.ic_password, DialogTone.DANGER)
            .setMessage(getString(R.string.profile_delete_password_message, viewModel.accountEmail))
            .setView(dialogBinding.root)
            .setNegativeButton(R.string.profile_cancel, null)
            .setPositiveButton(R.string.profile_delete_confirm, null)
            .create()

        dialog.setOnShowListener {
            dialog.stretchButtons()
            val deleteButton = dialog.getButton(DialogInterface.BUTTON_POSITIVE)
            dialog.tintPositiveDanger()
            deleteButton.setOnClickListener {
                val password = dialogBinding.etPassword.text?.toString().orEmpty()
                if (password.isEmpty()) {
                    dialogBinding.tilPassword.error = getString(R.string.profile_password_required)
                    return@setOnClickListener
                }
                dialog.dismiss()
                viewModel.deleteAccount(
                    EmailAuthProvider.getCredential(viewModel.accountEmail, password)
                )
            }
        }
        dialog.show()
    }

    private fun reauthenticateWithGoogle() {
        viewLifecycleOwner.lifecycleScope.launch {
            val credential = try {
                googleHelper.getFirebaseCredential()
            } catch (e: GetCredentialCancellationException) {
                return@launch // foydalanuvchi oynani yopdi
            } catch (e: Exception) {
                toast(R.string.profile_error_generic)
                return@launch
            }
            viewModel.deleteAccount(credential)
        }
    }

    // ---------- Tashqi harakatlar ----------

    private fun sendSupportEmail() {
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = "mailto:".toUri()
            putExtra(Intent.EXTRA_EMAIL, arrayOf(SUPPORT_EMAIL))
            putExtra(Intent.EXTRA_SUBJECT, "Finara support (v${appVersion()})")
        }
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            toast(R.string.profile_no_email_app)
        }
    }

    // ---------- Bildirishnomalar ----------

    /** Kechki signalni yangilaydi; yoqilganda telefon bildirishnoma chiqara olishini tekshiradi. */
    private fun onNotificationSettingChanged(enabled: Boolean) {
        val context = requireContext()
        ReminderScheduler.sync(context)
        if (!enabled || FinaraNotifier.canPost(context)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !FinaraNotifier.hasPermission(context)) {
            notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        } else {
            showNotificationsBlocked()
        }
    }

    /** Ruxsat yo'q yoki telefon sozlamalarida o'chirilgan: ilova ichidagi ro'yxat baribir ishlaydi. */
    private fun showNotificationsBlocked() {
        Snackbar.make(binding.root, R.string.profile_notif_blocked, Snackbar.LENGTH_LONG)
            .setAction(R.string.profile_notif_open_settings) { openNotificationSettings() }
            .show()
    }

    private fun openNotificationSettings() {
        val context = requireContext()
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri())
        }
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri()))
        }
    }

    private fun openUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
        } catch (e: ActivityNotFoundException) {
            toast(R.string.profile_no_browser)
        }
    }

    private fun shareCsv(csv: String) {
        viewLifecycleOwner.lifecycleScope.launch {
            val context = requireContext()
            val uri = withContext(Dispatchers.IO) {
                val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                val file = File(dir, "finara_transactions_$stamp.csv")
                file.writeText(csv, Charsets.UTF_8)
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, getString(R.string.export_subject))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, getString(R.string.profile_export_chooser)))
        }
    }

    private fun toast(@StringRes message: Int) =
        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()

    private fun appVersion(): String =
        try {
            requireContext().packageManager
                .getPackageInfo(requireContext().packageName, 0).versionName ?: "1.0"
        } catch (e: Exception) {
            "1.0"
        }

    private companion object {
        const val DASH = "—"
        const val SUPPORT_EMAIL = "ubaydullayevjasurbek777@gmail.com"
        const val PRIVACY_POLICY_URL =
            "https://github.com/ubaydullayevJasurbek/Finara/blob/main/PRIVACY.md"
    }
}
