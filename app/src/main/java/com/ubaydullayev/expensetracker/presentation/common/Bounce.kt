package com.ubaydullayev.expensetracker.presentation.common

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.EdgeEffect
import androidx.core.content.ContextCompat
import androidx.core.widget.NestedScrollView
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.recyclerview.widget.RecyclerView
import com.ubaydullayev.expensetracker.R
import kotlin.math.max

/**
 * PRUJINALI SCROLL (iOS'dagi kabi "rubber band").
 *
 * Ro'yxat tepasida pastga yoki pastida yuqoriga tortilsa, kontent barmoq ortidan siljiydi,
 * lekin qancha ko'p tortilsa shuncha qattiqroq qarshilik qiladi. Qo'yib yuborilganda
 * prujina bilan joyiga qaytadi. Tez fling chetga urilganda ham yumshoq "sakraydi".
 *
 * Android'ning standart effekti (cho'zilish / porlash) o'rniga ishlaydi: biz EdgeEffect'ni
 * o'zimiznikiga almashtiramiz va u hech narsa chizmaydi, faqat kontentni siljitadi.
 *
 * [FinaraBounce.attach] MainActivity'da bir marta ulanadi va har bir ekrandagi vertikal
 * scroll'larga o'zi o'rnatiladi - ekran kodiga hech narsa qo'shish shart emas.
 */
object FinaraBounce {

    private const val TAG = "FinaraBounce"

    /**
     * Tepadagi hero to'q bo'lgan ekranlar. Tepadan tortilganda hero pastga siljiydi va
     * uning ustida bo'sh joy ochiladi - u yerni oq fon emas, hero rangi bilan to'ldiramiz
     * (hero "cho'zilgandek" ko'rinadi). Rang chapdan o'ngga: hero gradientining tepa qatori.
     */
    private val TOP_COLORS: Map<Int, Pair<Int, Int>> = mapOf(
        R.id.homeScrollView to (R.color.fin_blue to R.color.fin_hero_mid),
        R.id.transactionScrollView to (R.color.fin_blue to R.color.fin_blue),
        R.id.analyticsScrollView to (R.color.fin_navy to R.color.fin_hero_mid),
        R.id.addTransactionScrollView to (R.color.fin_hero_mid to R.color.fin_navy),
        R.id.profileScrollView to (R.color.fin_blue_tint to R.color.fin_blue_tint),
        R.id.loginScrollView to (R.color.fin_hero_mid to R.color.fin_navy),
    )

    /** Har bir ekran (fragment) view'i yaratilganda uning scroll'lariga prujina o'rnatadi. */
    fun attach(fragmentManager: FragmentManager) {
        fragmentManager.registerFragmentLifecycleCallbacks(
            object : FragmentManager.FragmentLifecycleCallbacks() {
                override fun onFragmentViewCreated(fm: FragmentManager, f: Fragment, v: View, savedInstanceState: Bundle?) {
                    // Bottom sheet'lar o'zi tortib yopiladi - ular bilan to'qnashmasin
                    if (f is DialogFragment) return
                    install(v)
                }
            },
            /* recursive = */ true
        )
    }

    private fun install(root: View) {
        when (root) {
            is NestedScrollView -> installOn(root)
            is RecyclerView -> installOn(root)
        }
        // NestedScrollView ichidagilarni ko'rmaymiz: ular o'zi scroll qilmaydi
        if (root is ViewGroup && root !is NestedScrollView && root !is RecyclerView) {
            for (i in 0 until root.childCount) install(root.getChildAt(i))
        }
    }

    private fun installOn(scrollView: NestedScrollView) {
        val content = scrollView.getChildAt(0) ?: return
        val controller = BounceController(content, scrollView)
        try {
            // NestedScrollView effektlarni shu maydonlardan oladi (androidx.core, public @VisibleForTesting).
            // Reflection: maydon nomi o'zgarsa ham ilova yiqilmaydi, standart effekt qoladi.
            NestedScrollView::class.java.getDeclaredField("mEdgeGlowTop").apply {
                isAccessible = true
                set(scrollView, BounceEdgeEffect(scrollView.context, controller, top = true))
            }
            NestedScrollView::class.java.getDeclaredField("mEdgeGlowBottom").apply {
                isAccessible = true
                set(scrollView, BounceEdgeEffect(scrollView.context, controller, top = false))
            }
        } catch (e: ReflectiveOperationException) {
            Log.w(TAG, "NestedScrollView edge effects not replaced; keeping the system effect", e)
            return
        }
        scrollView.overScrollMode = View.OVER_SCROLL_ALWAYS

        TOP_COLORS[scrollView.id]?.let { (left, right) ->
            val reveal = TopRevealDrawable(
                ContextCompat.getColor(scrollView.context, left),
                ContextCompat.getColor(scrollView.context, right),
                scrollView.background,
            )
            scrollView.background = reveal
            controller.onOffset = { reveal.gap = it }
        }
    }

    private fun installOn(list: RecyclerView) {
        // Faqat o'zi vertikal scroll qiladigan ro'yxatlar (ichki, gorizontal ro'yxatlar emas)
        if (!list.isNestedScrollingEnabled) return
        if (list.layoutManager?.canScrollVertically() == false) return
        val controller = BounceController(list, list)
        list.edgeEffectFactory = object : RecyclerView.EdgeEffectFactory() {
            override fun createEdgeEffect(view: RecyclerView, direction: Int): EdgeEffect =
                when (direction) {
                    DIRECTION_TOP -> BounceEdgeEffect(view.context, controller, top = true)
                    DIRECTION_BOTTOM -> BounceEdgeEffect(view.context, controller, top = false)
                    else -> super.createEdgeEffect(view, direction)
                }
        }
        list.overScrollMode = View.OVER_SCROLL_ALWAYS
    }
}

/**
 * Bitta scroll uchun umumiy holat: tepa va past effektlari bir xil view'ni siljitadi
 * va bitta prujinani ishlatadi, shuning uchun bir-biri bilan urishmaydi.
 */
private class BounceController(
    private val target: View,
    private val host: View,
) {
    var onOffset: (Float) -> Unit = {}

    private val animation = SpringAnimation(target, DynamicAnimation.TRANSLATION_Y, 0f).apply {
        spring.stiffness = STIFFNESS
        spring.dampingRatio = DAMPING
        addUpdateListener { _, value, _ -> onOffset(value) }
        addEndListener { _, _, _, _ -> onOffset(target.translationY) }
    }

    val isSettling: Boolean get() = animation.isRunning
    val offset: Float get() = target.translationY
    val height: Float get() = host.height.toFloat()

    /** Prujina harakatda bo'lsa, barmoq uni ushlab oladi. */
    fun grab() {
        if (animation.isRunning) animation.cancel()
    }

    fun set(value: Float) {
        target.translationY = value
        onOffset(value)
    }

    fun release(startVelocity: Float = 0f) {
        if (offset == 0f && startVelocity == 0f) return
        animation.setStartVelocity(startVelocity)
        animation.animateToFinalPosition(0f)
    }

    private companion object {
        /** Yumshoq, lekin sust emas: ~300 ms ichida joyiga qaytadi, deyarli sakramaydi. */
        const val STIFFNESS = 420f
        const val DAMPING = 0.82f
    }
}

/**
 * Tizim effekti o'rniga: hech narsa chizmaydi, faqat kontentni rubber-band bilan siljitadi.
 *
 * Android 12+ da NestedScrollView/RecyclerView "tortilgan masofa"ni [getDistance] orqali
 * so'raydi va barmoq orqaga qaytsa [onPullDistance] ga manfiy qiymat beradi - shu orqali
 * kontent avval joyiga qaytadi, keyin ro'yxat scroll bo'la boshlaydi (xuddi iOS'dagidek).
 */
private class BounceEdgeEffect(
    context: Context,
    private val controller: BounceController,
    private val top: Boolean,
) : EdgeEffect(context) {

    /** Barmoq bosib o'tgan masofa, ko'rinish balandligiga nisbatan (0 = tortilmagan). */
    private var pull = 0f

    private val sign get() = if (top) 1f else -1f

    override fun onPull(deltaDistance: Float) {
        applyPull(deltaDistance)
    }

    override fun onPull(deltaDistance: Float, displacement: Float) {
        applyPull(deltaDistance)
    }

    override fun onPullDistance(deltaDistance: Float, displacement: Float): Float =
        applyPull(deltaDistance)

    override fun getDistance(): Float = pull

    override fun onRelease() {
        pull = 0f
        controller.release()
    }

    override fun onAbsorb(velocity: Int) {
        pull = 0f
        controller.grab()
        controller.release(startVelocity = sign * velocity * FLING_SHARE)
    }

    override fun isFinished(): Boolean = pull == 0f && !controller.isSettling

    override fun draw(canvas: Canvas): Boolean = false

    /** @return iste'mol qilingan qism (manfiy - qaytarilgan) */
    private fun applyPull(delta: Float): Float {
        val h = controller.height
        if (h <= 0f) return 0f
        if (controller.isSettling) {
            // Qaytayotgan kontentni ushlab oldik: masofani hozirgi joyidan qayta hisoblaymiz
            controller.grab()
            pull = inverse(max(0f, sign * controller.offset), h)
        }
        val next = max(0f, pull + delta)
        val consumed = next - pull
        pull = next
        controller.set(sign * rubberBand(pull, h))
        return consumed
    }

    private companion object {
        /** Kontent ko'pi bilan ko'rinish balandligining shuncha qismiga siljiydi. */
        const val LIMIT = 0.22f
        /** Boshida barmoq harakatining shuncha qismi kontentga o'tadi, keyin kamayib boradi. */
        const val RESISTANCE = 0.55f
        /** Fling tezligining qanchasi "sakrash"ga aylanadi. */
        const val FLING_SHARE = 0.12f

        /** iOS formulasi: x * c * d / (d + c * x). Cheksiz tortsa ham d dan oshmaydi. */
        fun rubberBand(pull: Float, h: Float): Float {
            val x = pull * h
            val d = LIMIT * h
            return x * RESISTANCE * d / (d + RESISTANCE * x)
        }

        fun inverse(offset: Float, h: Float): Float {
            val d = LIMIT * h
            if (offset >= d) return 0f
            return offset * d / (RESISTANCE * (d - offset)) / h
        }
    }
}

/**
 * Scroll'ning foni: tepadan tortilganda hero ustida ochilgan bo'shliqni hero rangi bilan
 * to'ldiradi. Qolgan joyda eski fon (yoki shaffof) chiziladi. View foni scroll bilan
 * birga siljimaydi, shuning uchun bo'shliq doim ekranning tepasida bo'ladi.
 */
private class TopRevealDrawable(
    private val leftColor: Int,
    private val rightColor: Int,
    private val base: Drawable?,
) : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    var gap: Float = 0f
        set(value) {
            if (field == value) return
            field = value
            invalidateSelf()
        }

    override fun onBoundsChange(bounds: android.graphics.Rect) {
        base?.bounds = bounds
        paint.shader = LinearGradient(
            bounds.left.toFloat(), 0f, bounds.right.toFloat(), 0f,
            leftColor, rightColor, Shader.TileMode.CLAMP
        )
    }

    override fun draw(canvas: Canvas) {
        base?.draw(canvas)
        if (gap > 0f) {
            val b = bounds
            // +1px: kontent chetida yarim piksel tirqish qolmasin
            canvas.drawRect(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.top + gap + 1f, paint)
        }
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
        base?.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
        base?.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
