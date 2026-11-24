package com.ubaydullayev.expensetracker.presentation.splash

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.auth.userProfileChangeRequest
import com.ubaydullayev.expensetracker.R
import com.ubaydullayev.expensetracker.core.auth.GoogleSignInHelper
import com.ubaydullayev.expensetracker.core.auth.SessionManager
import com.ubaydullayev.expensetracker.databinding.ScreenLoginSignUpBinding
import com.ubaydullayev.expensetracker.presentation.common.BaseFragment
import com.ubaydullayev.expensetracker.presentation.common.applySystemBarInsetsAsPadding
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await


class LoginSignUpScreen : BaseFragment<ScreenLoginSignUpBinding>() {

    private val auth: FirebaseAuth by lazy { Firebase.auth }
    private val googleHelper by lazy { GoogleSignInHelper(this, auth) }

    override val applySystemBarInsets: Boolean = false

    override val lightStatusBars: Boolean = false

    override fun inflateBinding(inflater: LayoutInflater, container: ViewGroup?) =
        ScreenLoginSignUpBinding.inflate(inflater, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Banner stays full-bleed under the transparent status bar; only the scrollable form
        // is inset for the navigation bar and any side display cutout (live WindowInsets).
        binding.formContainer.applySystemBarInsetsAsPadding(
            applyLeft = true,
            applyTop = false,
            applyRight = true,
            applyBottom = true,
        )

        setupInputs()
        setupPrimaryActions()
        setupSocialSignUp()
    }

    /** Clear each field's inline error as soon as the user edits it. */
    private fun setupInputs() = with(binding) {
        nameEdit.doAfterTextChanged { nameLayout.error = null }
        gmailEdit.doAfterTextChanged { gmailLayout.error = null }
        passwordEdit.doAfterTextChanged { passwordLayout.error = null }
    }

    private fun setupPrimaryActions() = with(binding) {
        createAccountBtn.setOnClickListener {
            if (!validateInputs()) return@setOnClickListener

            val name = nameEdit.text?.toString().orEmpty().trim()
            val email = gmailEdit.text?.toString().orEmpty().trim()
            val password = passwordEdit.text?.toString().orEmpty()

            register(name, email, password)
        }

        // Footer: "Already have an account? Sign in"
        signInBtn.setOnClickListener {
            findNavController().navigate(R.id.action_loginSignUpScreen_to_loginScreen)
        }
    }

    private fun setupSocialSignUp() = with(binding) {
        // Apple bilan kirish Android'da sozlanmagan: ishlamaydigan tugmani ko'rsatmaymiz
        appleBtn.visibility = View.GONE
        googleBtn.setOnClickListener { signInWithGoogle() }
    }

    /** Login ekrani bilan bir xil: GoogleSignInHelper (bir bosishda ishlaydi). */
    private fun signInWithGoogle() {
        binding.googleBtn.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            val signedIn = try {
                val user = googleHelper.signIn()
                SessionManager.getInstance(requireContext()).onSignedIn(user, rememberMe = true)
                true
            } catch (e: Exception) {
                binding.googleBtn.isEnabled = true
                GoogleSignInHelper.errorMessage(this@LoginSignUpScreen, e)?.let {
                    Toast.makeText(requireContext(), it, Toast.LENGTH_SHORT).show()
                }
                false
            }
            if (signedIn) findNavController().navigate(R.id.action_loginSignUpScreen_to_homeScreen)
        }
    }

    /** Entry point for the real account-creation call. */
    private fun register(name: String, email: String, password: String) = with(binding) {

        createAccountBtn.isEnabled = false

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val result = auth.createUserWithEmailAndPassword(email, password).await()

                val profileUpdate = userProfileChangeRequest {
                    displayName = name
                }
                val user = result.user ?: error("Sign-up returned no user")
                user.updateProfile(profileUpdate).await()
                SessionManager.getInstance(requireContext())
                    .onSignedIn(user, rememberMe = true, newName = name)
                findNavController().navigate(R.id.action_loginSignUpScreen_to_homeScreen)
            } catch (e: Exception) {
                createAccountBtn.isEnabled = true
                Toast.makeText(requireContext(), e.message, Toast.LENGTH_SHORT).show()
            }
        }


    }

    /** Returns true when all fields are valid; otherwise shows inline errors. */
    private fun validateInputs(): Boolean = with(binding) {
        var valid = true

        if (nameEdit.text.isNullOrBlank()) {
            nameLayout.error = getString(R.string.error_name_required)
            valid = false
        }
        if (gmailEdit.text.isNullOrBlank()) {
            gmailLayout.error = getString(R.string.error_email_required)
            valid = false
        }

        val password = passwordEdit.text?.toString().orEmpty()
        if (password.isBlank()) {
            passwordLayout.error = getString(R.string.error_password_required)
            valid = false
        }

        // Terms of Service must be accepted (Figma 262:108). MaterialCheckBox has no inline
        // error slot, so surface it as a toast.
        if (!termsCheck.isChecked) {
            Toast.makeText(
                requireContext(),
                getString(R.string.error_terms_required),
                Toast.LENGTH_SHORT
            ).show()
            valid = false
        }

        valid
    }
}
