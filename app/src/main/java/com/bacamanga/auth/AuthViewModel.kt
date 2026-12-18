package com.bacamanga.auth

import android.util.Patterns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.bacamanga.domain.model.AuthState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LoginUiState(
    val email: String = "",
    val password: String = "",
    val emailError: String? = null,
    val passwordError: String? = null,
    val isLoading: Boolean = false,
    val generalError: String? = null,
    val unverifiedEmail: String? = null,
    val infoMessage: String? = null
)

data class RegisterUiState(
    val username: String = "",
    val email: String = "",
    val phone: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val usernameError: String? = null,
    val emailError: String? = null,
    val phoneError: String? = null,
    val passwordError: String? = null,
    val confirmPasswordError: String? = null,
    val isLoading: Boolean = false,
    val generalError: String? = null
)

class AuthViewModel(
    private val authRepository: AuthRepository
) : ViewModel() {

    val authState: StateFlow<AuthState> = authRepository.authState
    val isSupabaseConfigured: Boolean get() = authRepository.isSupabaseConfigured

    private val _loginState = MutableStateFlow(LoginUiState())
    val loginState: StateFlow<LoginUiState> = _loginState.asStateFlow()

    private val _registerState = MutableStateFlow(RegisterUiState())
    val registerState: StateFlow<RegisterUiState> = _registerState.asStateFlow()

    private val _verificationBusy = MutableStateFlow(false)
    val verificationBusy: StateFlow<Boolean> = _verificationBusy.asStateFlow()

    private val _verificationFeedback = MutableStateFlow<String?>(null)
    val verificationFeedback: StateFlow<String?> = _verificationFeedback.asStateFlow()

    fun onLoginEmailChange(value: String) {
        _loginState.update { it.copy(email = value, emailError = null, generalError = null) }
    }

    fun onLoginPasswordChange(value: String) {
        _loginState.update { it.copy(password = value, passwordError = null, generalError = null) }
    }

    fun submitLogin(onSuccess: () -> Unit, onRequireEmailVerification: (String) -> Unit) {
        val state = _loginState.value
        val emailTrim = state.email.trim()
        var emailErr: String? = null
        var passErr: String? = null

        if (emailTrim.isEmpty()) {
            emailErr = "Email wajib diisi."
        } else if (!Patterns.EMAIL_ADDRESS.matcher(emailTrim).matches()) {
            emailErr = "Format email tidak valid."
        }
        if (state.password.isEmpty()) {
            passErr = "Kata sandi wajib diisi."
        }

        if (emailErr != null || passErr != null) {
            _loginState.update { it.copy(emailError = emailErr, passwordError = passErr) }
            return
        }

        viewModelScope.launch {
            _loginState.update {
                it.copy(isLoading = true, generalError = null, unverifiedEmail = null, infoMessage = null)
            }
            when (val res = authRepository.login(emailTrim, state.password)) {
                is LoginResult.Success -> {
                    _loginState.update { it.copy(isLoading = false, password = "") }
                    onSuccess()
                }
                is LoginResult.EmailNotVerified -> {
                    _loginState.update {
                        it.copy(
                            isLoading = false,
                            unverifiedEmail = res.email,
                            generalError = "Email belum diverifikasi. Silakan verifikasi email terlebih dahulu."
                        )
                    }
                    onRequireEmailVerification(res.email)
                }
                is LoginResult.Error -> {
                    _loginState.update {
                        it.copy(isLoading = false, generalError = res.message)
                    }
                }
            }
        }
    }

    fun sendPasswordReset(email: String) {
        val clean = email.trim()
        if (clean.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(clean).matches()) {
            _loginState.update { it.copy(generalError = "Masukkan alamat email yang valid untuk reset kata sandi.") }
            return
        }
        viewModelScope.launch {
            _loginState.update { it.copy(isLoading = true, generalError = null, infoMessage = null) }
            when (val res = authRepository.sendPasswordReset(clean)) {
                is ActionResult.Success -> {
                    _loginState.update { it.copy(isLoading = false, infoMessage = res.message) }
                }
                is ActionResult.Error -> {
                    _loginState.update { it.copy(isLoading = false, generalError = res.message) }
                }
            }
        }
    }

    fun onRegisterUsernameChange(value: String) {
        _registerState.update { it.copy(username = value, usernameError = null, generalError = null) }
    }

    fun onRegisterEmailChange(value: String) {
        _registerState.update { it.copy(email = value, emailError = null, generalError = null) }
    }

    fun onRegisterPhoneChange(value: String) {
        _registerState.update { it.copy(phone = value, phoneError = null, generalError = null) }
    }

    fun onRegisterPasswordChange(value: String) {
        _registerState.update { it.copy(password = value, passwordError = null, generalError = null) }
    }

    fun onRegisterConfirmPasswordChange(value: String) {
        _registerState.update {
            it.copy(confirmPassword = value, confirmPasswordError = null, generalError = null)
        }
    }

    fun submitRegister(
        onSuccess: () -> Unit,
        onVerificationRequired: (String) -> Unit
    ) {
        val state = _registerState.value
        val usernameTrim = state.username.trim()
        val emailTrim = state.email.trim()
        val phoneNormalized = state.phone.replace(Regex("[\\s-]"), "").trim()

        val usernameErr = when {
            usernameTrim.isEmpty() -> "Username wajib diisi."
            usernameTrim.length < 3 -> "Username minimal 3 karakter."
            !usernameTrim.matches(Regex("^[a-zA-Z0-9_]{3,24}$")) ->
                "Username hanya boleh berisi huruf, angka, dan underscore (_)."
            else -> null
        }

        val emailErr = when {
            emailTrim.isEmpty() -> "Email wajib diisi."
            !Patterns.EMAIL_ADDRESS.matcher(emailTrim).matches() -> "Format email tidak valid."
            else -> null
        }

        val phoneErr = when {
            phoneNormalized.isEmpty() -> "Nomor HP wajib diisi."
            !phoneNormalized.matches(Regex("^\\+?[0-9]{9,15}$")) ->
                "Format nomor HP tidak valid (contoh: 081234567890)."
            else -> null
        }

        val passErr = when {
            state.password.isEmpty() -> "Kata sandi wajib diisi."
            state.password.length < 8 -> "Kata sandi minimal 8 karakter."
            else -> null
        }

        val confirmErr = when {
            state.confirmPassword.isEmpty() -> "Konfirmasi kata sandi wajib diisi."
            state.confirmPassword != state.password -> "Konfirmasi kata sandi tidak sama."
            else -> null
        }

        if (listOf(usernameErr, emailErr, phoneErr, passErr, confirmErr).any { it != null }) {
            _registerState.update {
                it.copy(
                    usernameError = usernameErr,
                    emailError = emailErr,
                    phoneError = phoneErr,
                    passwordError = passErr,
                    confirmPasswordError = confirmErr
                )
            }
            return
        }

        viewModelScope.launch {
            _registerState.update { it.copy(isLoading = true, generalError = null) }
            when (
                val res = authRepository.register(
                    username = usernameTrim,
                    email = emailTrim,
                    phone = phoneNormalized,
                    password = state.password
                )
            ) {
                is RegisterResult.Success -> {
                    _registerState.update {
                        it.copy(isLoading = false, password = "", confirmPassword = "")
                    }
                    onSuccess()
                }
                is RegisterResult.EmailVerificationRequired -> {
                    _registerState.update {
                        it.copy(isLoading = false, password = "", confirmPassword = "")
                    }
                    onVerificationRequired(res.email)
                }
                is RegisterResult.Error -> {
                    _registerState.update {
                        it.copy(isLoading = false, generalError = res.message)
                    }
                }
            }
        }
    }

    fun resendVerification(email: String) {
        viewModelScope.launch {
            _verificationBusy.value = true
            _verificationFeedback.value = null
            when (val res = authRepository.resendVerificationEmail(email)) {
                is ActionResult.Success -> _verificationFeedback.value = res.message
                is ActionResult.Error -> _verificationFeedback.value = res.message
            }
            _verificationBusy.value = false
        }
    }

    class Factory(private val authRepository: AuthRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AuthViewModel(authRepository) as T
        }
    }
}
