package com.jokercapital.delivery

import android.app.Activity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.google.firebase.FirebaseException
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.jokercapital.delivery.data.Repo
import com.jokercapital.delivery.data.YemenPhone
import java.util.concurrent.TimeUnit

enum class AuthStep { PHONE, CODE }

class DriverAuthViewModel : ViewModel() {
    var step by mutableStateOf(AuthStep.PHONE)
    var busy by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var phoneShown by mutableStateOf("")

    private var verificationId: String? = null
    private var resendToken: PhoneAuthProvider.ForceResendingToken? = null

    private val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
        override fun onVerificationCompleted(credential: PhoneAuthCredential) {
            signIn(credential)
        }

        override fun onVerificationFailed(e: FirebaseException) {
            busy = false
            error = "تعذر إرسال الرمز: ${e.localizedMessage}"
        }

        override fun onCodeSent(id: String, token: PhoneAuthProvider.ForceResendingToken) {
            verificationId = id
            resendToken = token
            busy = false
            step = AuthStep.CODE
        }
    }

    fun sendCode(activity: Activity, rawPhone: String) {
        val phone = YemenPhone.normalize(rawPhone)
        if (phone == null) {
            error = "أدخل رقماً يمنياً صحيحاً: 9 أرقام تبدأ بـ 77 أو 78 أو 73 أو 71 أو 70"
            return
        }
        busy = true
        error = null
        phoneShown = phone
        val builder = PhoneAuthOptions.newBuilder(Repo.auth)
            .setPhoneNumber(phone)
            .setTimeout(60L, TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(callbacks)
        resendToken?.let { builder.setForceResendingToken(it) }
        PhoneAuthProvider.verifyPhoneNumber(builder.build())
    }

    fun verify(code: String) {
        val id = verificationId ?: return
        if (code.length < 6) { error = "أدخل الرمز المكون من 6 أرقام"; return }
        busy = true
        error = null
        signIn(PhoneAuthProvider.getCredential(id, code))
    }

    fun backToPhone() { step = AuthStep.PHONE; error = null }

    private fun signIn(credential: PhoneAuthCredential) {
        Repo.auth.signInWithCredential(credential).addOnCompleteListener {
            busy = false
            if (!it.isSuccessful) error = "الرمز غير صحيح أو منتهي"
        }
    }
}
