package com.ubaydullayev.expensetracker.core.auth

import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import androidx.fragment.app.Fragment
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.ubaydullayev.expensetracker.R
import kotlinx.coroutines.tasks.await

/**
 * "Continue with Google" tugmasi uchun yagona joy (Login, Sign up, akkauntni o'chirishda qayta tasdiqlash).
 *
 * Tugma uchun GetSignInWithGoogleOption ishlatiladi: u har bosishda akkaunt tanlash oynasini
 * ochadi. Avvalgi GetGoogleIdOption "one-tap" oynasi uchun mo'ljallangan, Google uni ataylab
 * cheklaydi (oyna yopilgandan keyin bir muddat bekor qilinadi) - tugma 2-3 marta bosilgandagina
 * ishlashining sababi shu edi.
 */
class GoogleSignInHelper(
    private val fragment: Fragment,
    private val auth: FirebaseAuth
) {

    private val credentialManager by lazy { CredentialManager.create(fragment.requireContext()) }

    /** Google orqali kiradi va kirgan foydalanuvchini qaytaradi. */
    suspend fun signIn(): FirebaseUser {
        val result = auth.signInWithCredential(getFirebaseCredential()).await()
        return result.user ?: error("Google sign-in returned no user")
    }

    /** Akkaunt tanlash oynasini ochib, Firebase credential'ini qaytaradi. */
    suspend fun getFirebaseCredential(): AuthCredential {
        val option = GetSignInWithGoogleOption
            .Builder(fragment.getString(R.string.default_web_client_id))
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(option)
            .build()

        val credential = credentialManager.getCredential(fragment.requireContext(), request).credential

        if (credential !is CustomCredential || credential.type !in GOOGLE_CREDENTIAL_TYPES) {
            throw IllegalStateException("Unexpected credential type")
        }

        val token = GoogleIdTokenCredential.createFrom(credential.data).idToken
        return GoogleAuthProvider.getCredential(token, null)
    }

    companion object {
        /** Kutubxona versiyasiga qarab Google ikkala turdan birini qaytaradi. */
        private val GOOGLE_CREDENTIAL_TYPES = setOf(
            GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL,
            "com.google.android.libraries.identity.googleid.TYPE_GOOGLE_ID_TOKEN_SIWG_CREDENTIAL"
        )

        /**
         * Foydalanuvchiga ko'rsatiladigan xabar. null - hech narsa ko'rsatilmaydi
         * (foydalanuvchi oynani o'zi yopdi, bu xato emas).
         */
        fun errorMessage(fragment: Fragment, e: Exception): String? = when (e) {
            is GetCredentialCancellationException -> null
            is NoCredentialException -> fragment.getString(R.string.google_error_no_account)
            is FirebaseNetworkException -> fragment.getString(R.string.google_error_network)
            else -> fragment.getString(R.string.google_error_generic)
        }
    }
}
