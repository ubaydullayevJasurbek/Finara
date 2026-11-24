package com.ubaydullayev.expensetracker.presentation.common

import android.os.Bundle
import android.view.animation.AnimationUtils
import androidx.recyclerview.widget.RecyclerView
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.NavOptions
import androidx.navigation.fragment.NavHostFragment
import com.google.android.material.transition.MaterialFadeThrough
import com.google.android.material.transition.MaterialSharedAxis
import com.ubaydullayev.expensetracker.R
import com.ubaydullayev.expensetracker.presentation.addTransaction.AddTransactionScreen
import com.ubaydullayev.expensetracker.presentation.budget.BudgetScreen
import com.ubaydullayev.expensetracker.presentation.home.HomeScreen
import com.ubaydullayev.expensetracker.presentation.profile.ProfileScreen
import com.ubaydullayev.expensetracker.presentation.splash.SplashScreen
import com.ubaydullayev.expensetracker.presentation.transaction.TransactionScreen
import com.ubaydullayev.expensetracker.presentation.transactionDetail.TransactionDetailScreen

/**
 * FINARA ANIMATSIYALARI - ekranlar orasidagi munosabatga qarab bir xil qoida:
 *
 * - Pastki tablar (Home, Transactions, Budget, Profile): Fade through.
 *   Tablar teng darajada, yo'nalish yo'q.
 * - Chuqurroq ekran (Saving Goals, Notifications, Login -> Sign up...): Shared axis X.
 *   Oldinga o'ngdan kiradi, orqaga chapga ketadi.
 * - Add Transaction: Shared axis Y, pastdan ko'tariladi (modal his).
 * - Transactions -> Transaction Detail: container transform (TransactionScreen va
 *   TransactionDetailScreen o'zi boshqaradi).
 * - Bottom sheet'lar o'z animatsiyasi bilan.
 *
 * Telefonda "Animatsiyalarni o'chirish" yoqilgan bo'lsa, Material transition'lar o'zi o'chadi.
 */
object FinaraMotion {
    const val TAB_MS = 250L
    const val AXIS_MS = 300L
    const val CONTAINER_MS = 350L

    fun fadeThrough() = MaterialFadeThrough().apply { duration = TAB_MS }

    fun axisX(forward: Boolean) =
        MaterialSharedAxis(MaterialSharedAxis.X, forward).apply { duration = AXIS_MS }

    fun axisY(forward: Boolean) =
        MaterialSharedAxis(MaterialSharedAxis.Y, forward).apply { duration = AXIS_MS }
}

/**
 * MainActivity'da bir marta ulanadi va barcha ekranlarga animatsiya beradi:
 * 1. Har bir fragment yaratilishida - o'z kirish/qaytish animatsiyasi (turiga qarab).
 * 2. Har bir navigatsiyada - chiqib ketayotgan ekranga mos chiqish animatsiyasi
 *    (tabdan tabga - fade, chuqurroqqa - o'qi bo'ylab, Add Transaction'ga - pastdan).
 */
class MotionCoordinator(
    private val navHost: NavHostFragment,
    private val navController: NavController
) {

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
            f is DialogFragment -> Unit // bottom sheet'lar o'z animatsiyasi bilan
            f is SplashScreen -> Unit    // birinchi ekran
            f is TransactionDetailScreen -> Unit // container transform o'zida
            f.isTab() -> f.setAll(FinaraMotion::fadeThrough)
            f is AddTransactionScreen -> {
                f.enterTransition = FinaraMotion.axisY(forward = true)
                f.returnTransition = FinaraMotion.axisY(forward = false)
            }
            else -> {
                f.enterTransition = FinaraMotion.axisX(forward = true)
                f.returnTransition = FinaraMotion.axisX(forward = false)
                f.exitTransition = FinaraMotion.axisX(forward = true)
                f.reenterTransition = FinaraMotion.axisX(forward = false)
            }
        }
    }

    /**
     * navigate() tranzaksiyani darhol emas, keyingi kadrda bajaradi. Shuning uchun bu yerda
     * hozirgi (chiqib ketayotgan) ekranga chiqish animatsiyasini berishga ulguramiz.
     * Orqaga qaytishda (pop) chiqish animatsiyasi ishlatilmaydi, shuning uchun zarari yo'q.
     */
    private fun prepareExit(destination: NavDestination) {
        val current = navHost.childFragmentManager.primaryNavigationFragment ?: return
        if (current is DialogFragment) return

        when {
            // Dialog va sheet'lar ekranni almashtirmaydi
            destination.navigatorName == "dialog" -> Unit
            // TransactionScreen o'zi tayyorlaydi (container transform)
            destination.id == R.id.transactionDetailScreen -> Unit
            destination.id in TAB_IDS && current.isTab() -> {
                current.exitTransition = FinaraMotion.fadeThrough()
                current.reenterTransition = FinaraMotion.fadeThrough()
            }
            destination.id == R.id.addTransactionScreen -> {
                current.exitTransition = FinaraMotion.axisY(forward = true)
                current.reenterTransition = FinaraMotion.axisY(forward = false)
            }
            destination.id !in TAB_IDS -> {
                current.exitTransition = FinaraMotion.axisX(forward = true)
                current.reenterTransition = FinaraMotion.axisX(forward = false)
            }
        }
    }

    private fun Fragment.isTab() =
        this is HomeScreen || this is TransactionScreen || this is BudgetScreen || this is ProfileScreen

    private fun Fragment.setAll(make: () -> Any) {
        enterTransition = make()
        exitTransition = make()
        reenterTransition = make()
        returnTransition = make()
    }

    private companion object {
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
 * holati saqlanadi va Fade through animatsiyasi ishlaydi.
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
