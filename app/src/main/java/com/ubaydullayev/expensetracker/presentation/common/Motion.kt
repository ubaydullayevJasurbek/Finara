package com.ubaydullayev.expensetracker.presentation.common

import android.os.Bundle
import android.view.Gravity
import android.view.animation.PathInterpolator
import android.view.animation.AnimationUtils
import androidx.recyclerview.widget.RecyclerView
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.NavOptions
import androidx.navigation.fragment.NavHostFragment
import androidx.transition.Fade
import androidx.transition.Slide
import com.google.android.material.transition.Hold
import com.ubaydullayev.expensetracker.R
import com.ubaydullayev.expensetracker.presentation.addTransaction.AddTransactionScreen
import com.ubaydullayev.expensetracker.presentation.budget.BudgetScreen
import com.ubaydullayev.expensetracker.presentation.home.HomeScreen
import com.ubaydullayev.expensetracker.presentation.profile.ProfileScreen
import com.ubaydullayev.expensetracker.presentation.splash.SplashScreen
import com.ubaydullayev.expensetracker.presentation.transaction.TransactionScreen
import com.ubaydullayev.expensetracker.presentation.transactionDetail.TransactionDetailScreen

/**
 * FINARA ANIMATSIYALARI.
 *
 * Asosiy qoida: o'tish paytida hech qachon ikkala ekran bir vaqtda shaffof bo'lmasin.
 * Oldingi fade-through / shared-axis o'tishlarida eski ekran avval yo'qolib, yangisi
 * keyin paydo bo'lardi - oradagi kadrlarda orqadagi och fon ko'rinib "oq chaqnash" berardi.
 * Endi har bir o'tishda ekranlar to'liq shaffofsiz qoladi:
 *
 * - Pastki tablar (Home, Transactions, Budget, Profile): yangi tab eski tab USTIDA
 *   paydo bo'ladi (fade in), eskisi esa o'sha vaqt davomida joyida turadi (Hold).
 * - Chuqurroq ekran (Analytics, Saving Goals, Notifications, Login -> Sign up...):
 *   "push" - yangi ekran o'ngdan kiradi, eskisi bir xil tezlikda chapga chiqadi.
 *   Orqaga qaytishda teskari. Ikkala ekran yonma-yon harakatlanadi, orada bo'shliq yo'q.
 * - Add Transaction: xuddi shunday, lekin vertikal - pastdan ko'tariladi.
 * - Splash -> keyingi ekran: keyingi ekran splash ustida paydo bo'ladi.
 * - Transactions -> Transaction Detail: container transform (ro'yxat Hold bilan turadi).
 * - Bottom sheet'lar o'z animatsiyasi bilan.
 *
 * Telefonda "Animatsiyalarni o'chirish" yoqilgan bo'lsa, transition'lar o'zi o'chadi.
 */
object FinaraMotion {
    const val TAB_MS = 220L
    const val PUSH_MS = 320L
    const val CONTAINER_MS = 350L

    /** Material "emphasized decelerate": tez boshlanib, yumshoq to'xtaydi. */
    private fun ease() = PathInterpolator(0.05f, 0.7f, 0.1f, 1f)

    /** Yangi tab (yoki splash'dan keyingi ekran) eski ekran ustida paydo bo'ladi. */
    fun fadeIn(ms: Long = TAB_MS) = Fade(Fade.IN).apply {
        duration = ms
        interpolator = ease()
    }

    /** Chiqib ketayotgan ekran yangisi to'liq paydo bo'lguncha joyida turadi. */
    fun hold(ms: Long = TAB_MS) = Hold().apply { duration = ms }

    /**
     * Ekranni to'liq kenglik/balandlik bo'ylab suradi. Kirayotgan va chiqayotgan ekran
     * bir xil davomiylik va interpolator bilan suriladi, shuning uchun doim yonma-yon turadi.
     */
    fun slide(edge: Int) = Slide(edge).apply {
        duration = PUSH_MS
        interpolator = ease()
    }
}

/**
 * MainActivity'da bir marta ulanadi va barcha ekranlarga animatsiya beradi:
 * 1. Har bir fragment yaratilishida - o'z kirish/qaytish animatsiyasi (turiga qarab).
 * 2. Har bir navigatsiyada - chiqib ketayotgan ekranga mos chiqish animatsiyasi.
 */
class MotionCoordinator(
    private val navHost: NavHostFragment,
    private val navController: NavController
) {

    /** Splash'dan keyingi ekran o'ngdan surilmasdan, splash ustida paydo bo'lishi uchun. */
    private var fadeNextEnter = false

    fun attach() {
        navHost.childFragmentManager.registerFragmentLifecycleCallbacks(
            object : FragmentManager.FragmentLifecycleCallbacks() {
                override fun onFragmentPreCreated(fm: FragmentManager, f: Fragment, savedInstanceState: Bundle?) {
                    applyOwnMotion(f)
                }
            },
            false
        )
        navController.addOnDestinationChangedListener { _, destination, _ ->
            prepareExit(destination)
        }
    }

    /** Fragment o'zi kirganda va orqaga qaytib chiqib ketganda. */
    private fun applyOwnMotion(f: Fragment) {
        when {
            f is DialogFragment -> return // bottom sheet'lar o'z animatsiyasi bilan
            f is SplashScreen -> Unit      // birinchi ekran
            f is TransactionDetailScreen -> Unit // container transform o'zida
            f.isTab() -> {
                f.enterTransition = FinaraMotion.fadeIn()
                f.reenterTransition = FinaraMotion.fadeIn()
                f.exitTransition = FinaraMotion.hold()
                f.returnTransition = FinaraMotion.hold()
            }
            f is AddTransactionScreen -> {
                f.enterTransition = FinaraMotion.slide(Gravity.BOTTOM)
                f.returnTransition = FinaraMotion.slide(Gravity.BOTTOM)
            }
            else -> {
                f.enterTransition = FinaraMotion.slide(Gravity.END)
                f.returnTransition = FinaraMotion.slide(Gravity.END)
                f.exitTransition = FinaraMotion.slide(Gravity.START)
                f.reenterTransition = FinaraMotion.slide(Gravity.START)
            }
        }
        if (fadeNextEnter) {
            fadeNextEnter = false
            f.enterTransition = FinaraMotion.fadeIn(SPLASH_MS)
        }
    }

    /**
     * navigate() tranzaksiyani darhol emas, keyingi kadrda bajaradi. Shuning uchun bu yerda
     * hozirgi (chiqib ketayotgan) ekranga chiqish animatsiyasini berishga ulguramiz.
     * Orqaga qaytishda (pop) bu listener ham chaqiriladi, lekin u holda exitTransition
     * ishlatilmaydi (returnTransition ishlaydi), shuning uchun zarari yo'q.
     */
    private fun prepareExit(destination: NavDestination) {
        val current = navHost.childFragmentManager.primaryNavigationFragment ?: return
        if (current is DialogFragment) return

        when {
            // Dialog va sheet'lar ekranni almashtirmaydi
            destination.navigatorName == "dialog" -> Unit
            // TransactionScreen o'zi tayyorlaydi (container transform)
            destination.id == R.id.transactionDetailScreen -> Unit
            current is SplashScreen -> {
                current.exitTransition = FinaraMotion.hold(SPLASH_MS)
                fadeNextEnter = true
            }
            destination.id in TAB_IDS && current.isTab() -> {
                current.exitTransition = FinaraMotion.hold()
                current.returnTransition = FinaraMotion.hold()
                current.reenterTransition = FinaraMotion.fadeIn()
            }
            destination.id == R.id.addTransactionScreen -> {
                current.exitTransition = FinaraMotion.slide(Gravity.TOP)
                current.reenterTransition = FinaraMotion.slide(Gravity.TOP)
            }
            destination.id !in TAB_IDS -> {
                current.exitTransition = FinaraMotion.slide(Gravity.START)
                current.reenterTransition = FinaraMotion.slide(Gravity.START)
            }
            // Chuqur ekrandan tabga oldinga (masalan, kirishdan keyin Home):
            // tab uning ustida paydo bo'ladi, eski ekran turib turadi.
            else -> current.exitTransition = FinaraMotion.hold()
        }
    }

    private fun Fragment.isTab() =
        this is HomeScreen || this is TransactionScreen || this is BudgetScreen || this is ProfileScreen

    private companion object {
        const val SPLASH_MS = 250L
        val TAB_IDS = setOf(
            R.id.homeScreen, R.id.transactionScreen, R.id.budgetScreen, R.id.profileScreen
        )
    }
}


/**
 * Ilova ishga tushgandan beri qaysi "birinchi marta" animatsiyalar o'ynalgan.
 * Tablar har almashganda qayta yaratiladi: bunday animatsiyalar har safar o'ynasa,
 * ilova bezovta va sekin tuyuladi. Shuning uchun ular sessiyada bir marta o'ynaydi.
 */
object MotionMemory {
    private val played = mutableSetOf<String>()

    /** true - bu kalit uchun birinchi marta (va endi belgilandi). */
    fun firstTime(key: String): Boolean = played.add(key)
}

/**
 * Ro'yxat birinchi marta to'lganda elementlar ketma-ket paydo bo'ladi.
 * [key] bo'yicha ilova sessiyasida bir marta: tab almashganda qayta o'ynamaydi.
 */
fun RecyclerView.playEnterAnimationOnce(hasItems: Boolean, key: String) {
    if (!hasItems || getTag(R.id.tag_list_animated) == true) return
    setTag(R.id.tag_list_animated, true)
    if (!MotionMemory.firstTime("list:$key")) return
    layoutAnimation = AnimationUtils.loadLayoutAnimation(context, R.anim.layout_list_enter)
    scheduleLayoutAnimation()
}

/**
 * Pastki menyu bilan bir xil tab almashinuvi: tablar back stack'ga ustma-ust yig'ilmaydi,
 * holati saqlanadi va yangi tab eski tab ustida paydo bo'ladi.
 * MainActivity (pastki menyu) va Home'dagi "See all" havolalari shuni ishlatadi.
 */
fun NavController.navigateToTab(destinationId: Int) {
    if (currentDestination?.id == destinationId) return
    val options = NavOptions.Builder()
        .setLaunchSingleTop(true)
        .setRestoreState(true)
        .setPopUpTo(R.id.homeScreen, /* inclusive = */ false, /* saveState = */ true)
        .build()
    navigate(destinationId, null, options)
}
