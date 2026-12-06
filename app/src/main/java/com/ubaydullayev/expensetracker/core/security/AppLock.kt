package com.ubaydullayev.expensetracker.core.security

import android.content.Context
import android.os.SystemClock
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/**
 * Ilova qulfi: Finara ochilganda yoki fonda 1 daqiqadan ko'p turgandan keyin barmoq izi,
 * yuz yoki telefonning ekran qulfi (PIN, parol, chizma) so'raladi.
 *
 * Telefonning o'z qulfi ishlatiladi - Finara alohida PIN saqlamaydi, shuning uchun
 * "PIN ni unutdim" muammosi yo'q. Qulf yoqilganligi UserPreferences'da saqlanadi.
 */
object AppLock {

    /** Barmoq izi / yuz yoki telefon PIN-kodi - qaysi biri sozlangan bo'lsa. */
    private const val AUTHENTICATORS = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

    /** Fonda shundan kam turgan bo'lsa (kamera, fayl tanlash), qayta so'ralmaydi. */
    private const val GRACE_MS = 60_000L

    /** Oxirgi marta fonga o'tgan vaqt; 0 - ilova endi ochildi. */
    private var backgroundAt = 0L

    /** Qulf ochilganmi (shu ishga tushirish davomida). */
    private var unlocked = false

    /** Telefonda ekran qulfi yoki barmoq izi sozlanganmi. */
    fun isAvailable(context: Context): Boolean =
        BiometricManager.from(context).canAuthenticate(AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS

    fun onBackground() {
        backgroundAt = SystemClock.elapsedRealtime()
    }

    /** Ilova oldinga chiqqanda: qulf ekranini ko'rsatish kerakmi. */
    fun shouldLock(enabled: Boolean): Boolean {
        if (!enabled) return false
        if (!unlocked) return true
        val away = SystemClock.elapsedRealtime() - backgroundAt
        if (backgroundAt != 0L && away > GRACE_MS) unlocked = false
        return !unlocked
    }

    fun markUnlocked() {
        unlocked = true
        backgroundAt = 0L
    }

    /**
     * Tizim oynasini ko'rsatadi. [onSuccess] faqat muvaffaqiyatli tasdiqlashda; foydalanuvchi
     * bekor qilsa yoki xato bo'lsa [onFailure] (qulf ekrani qoladi, qayta urinish mumkin).
     */
    fun authenticate(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onFailure: () -> Unit = {},
    ) {
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    onFailure()
                }
                // onAuthenticationFailed: barmoq tanilmadi - tizim oynasi o'zi qayta so'raydi
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(AUTHENTICATORS)
            .build()
        prompt.authenticate(info)
    }
}
