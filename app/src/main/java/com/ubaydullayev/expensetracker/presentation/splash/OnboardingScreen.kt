package com.ubaydullayev.expensetracker.presentation.splash

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.edit
import androidx.navigation.fragment.findNavController
import androidx.viewpager2.widget.ViewPager2
import com.ubaydullayev.expensetracker.R
import com.ubaydullayev.expensetracker.adapter.onboardingadapter.OnboardingAdapter
import com.ubaydullayev.expensetracker.adapter.onboardingadapter.OnboardingPage
import com.ubaydullayev.expensetracker.databinding.ScreenOnboardingBinding
import com.ubaydullayev.expensetracker.presentation.common.BaseFragment

class OnboardingScreen : BaseFragment<ScreenOnboardingBinding>() {

    // The green illustration panel bleeds under the status bar (white icons), while the bottom
    // still clears the navigation bar.
    override val insetTop: Boolean = false
    override val lightStatusBars: Boolean = false

    override fun inflateBinding(inflater: LayoutInflater, container: ViewGroup?) =
        ScreenOnboardingBinding.inflate(inflater, container, false)

    private val pages by lazy {
        listOf(
            OnboardingPage(
                panelBg = R.drawable.bg_onb_panel_1,
                glyph = R.drawable.ic_onb_track,
                chip = getString(R.string.onb_track_chip),
                chipBg = R.color.onb_tint_green,
                chipText = R.color.onb_brand_primary,
                pill1 = "+$5,240", pill1Dot = R.color.onb_pill_green,
                pill2 = "−$84.20", pill2Dot = R.color.onb_pill_coral,
                title = getString(R.string.onb_track_title),
                subtitle = getString(R.string.onb_track_subtitle),
            ),
            OnboardingPage(
                panelBg = R.drawable.bg_onb_panel_2,
                glyph = R.drawable.ic_onb_budget,
                chip = getString(R.string.onb_budget_chip),
                chipBg = R.color.onb_tint_blue,
                chipText = R.color.onb_accent_blue,
                pill1 = getString(R.string.onb_budget_pill1), pill1Dot = R.color.onb_pill_blue,
                pill2 = getString(R.string.onb_budget_pill2), pill2Dot = R.color.onb_pill_green,
                title = getString(R.string.onb_budget_title),
                subtitle = getString(R.string.onb_budget_subtitle),
            ),
            OnboardingPage(
                panelBg = R.drawable.bg_onb_panel_3,
                // Avval "AI Insights" edi: ilovada bunday funksiya yo'q (audit, P0 #1). Endi real funksiya.
                glyph = R.drawable.ic_onb_scan,
                chip = getString(R.string.onb_scan_chip),
                chipBg = R.color.onb_tint_purple,
                chipText = R.color.onb_accent_purple,
                pill1 = "$42.80", pill1Dot = R.color.onb_pill_purple,
                pill2 = getString(R.string.onb_scan_pill2), pill2Dot = R.color.onb_pill_teal,
                title = getString(R.string.onb_scan_title),
                subtitle = getString(R.string.onb_scan_subtitle),
            ),
            OnboardingPage(
                panelBg = R.drawable.bg_onb_panel_4,
                glyph = R.drawable.ic_onb_goals,
                chip = getString(R.string.onb_goals_chip),
                chipBg = R.color.onb_tint_green,
                chipText = R.color.onb_brand_primary,
                pill1 = getString(R.string.onb_goals_pill1), pill1Dot = R.color.onb_pill_green,
                pill2 = getString(R.string.onb_goals_pill2), pill2Dot = R.color.onb_pill_amber,
                title = getString(R.string.onb_goals_title),
                subtitle = getString(R.string.onb_goals_subtitle),
            ),
        )
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.viewPager.adapter = OnboardingAdapter(pages)
        // Sahifalar almashganda: eskisi biroz kichrayib so'nadi, yangisi kattalashib keladi
        binding.viewPager.setPageTransformer { page, position ->
            val distance = kotlin.math.abs(position).coerceAtMost(1f)
            val scale = 1f - distance * 0.12f
            page.scaleX = scale
            page.scaleY = scale
            page.alpha = 1f - distance * 0.6f
        }
        binding.viewPager.isUserInputEnabled = false
        binding.tabIndicator.attachTo(binding.viewPager)

        binding.viewPager.registerOnPageChangeCallback(
            object : ViewPager2.OnPageChangeCallback() {
                override fun onPageSelected(position: Int) {
                    super.onPageSelected(position)
                    bindChrome(position)
                }
            }
        )
        bindChrome(binding.viewPager.currentItem)

        // Bosilgandagi ripple ham yumaloq bo'lsin (to'rtburchak bo'lib burchaklardan chiqmasin)
        binding.btnGetStarted.clipToOutline = true
        binding.btnGetStarted.setOnClickListener {
            val current = binding.viewPager.currentItem
            if (current < pages.lastIndex) {
                binding.viewPager.currentItem = current + 1
            } else {
                finishOnboarding()
            }
        }
        binding.btnSkip.setOnClickListener { finishOnboarding() }
        binding.txtSignIn.setOnClickListener { finishOnboarding() }
    }

    /** Skip / CTA label / sign-in row depend on whether we're on the last page. */
    private fun bindChrome(position: Int) {
        val isLast = position == pages.lastIndex
        binding.ctaText.setText(if (isLast) R.string.get_started else R.string.onb_next)
        binding.btnSkip.visibility = if (isLast) View.INVISIBLE else View.VISIBLE
        binding.signInRow.visibility = if (isLast) View.VISIBLE else View.GONE
    }

    private fun finishOnboarding() {
        requireContext()
            .getSharedPreferences("app", Context.MODE_PRIVATE)
            .edit { putBoolean("onboarding_done", true) }

        findNavController().navigate(R.id.action_onboardingScreen_to_loginScreen)
    }
}
