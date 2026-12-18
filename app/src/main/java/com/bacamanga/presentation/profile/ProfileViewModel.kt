package com.bacamanga.presentation.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.bacamanga.auth.ActionResult
import com.bacamanga.auth.AuthRepository
import com.bacamanga.data.local.UserPreferencesRepository
import com.bacamanga.domain.model.AuthState
import com.bacamanga.domain.model.ImageQuality
import com.bacamanga.domain.model.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EditProfileUiState(
    val username: String = "",
    val phone: String = "",
    val usernameError: String? = null,
    val phoneError: String? = null,
    val isSaving: Boolean = false,
    val message: String? = null,
    val isError: Boolean = false
)

class ProfileViewModel(
    private val authRepository: AuthRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    val authState: StateFlow<AuthState> = authRepository.authState

    val themeMode: StateFlow<ThemeMode> = preferencesRepository.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThemeMode.SYSTEM)

    val imageQuality: StateFlow<ImageQuality> = preferencesRepository.imageQuality
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ImageQuality.DATA_SAVER)

    private val _editState = MutableStateFlow(EditProfileUiState())
    val editState: StateFlow<EditProfileUiState> = _editState.asStateFlow()

    fun loadCurrentProfileIntoEditor() {
        val profile = (authState.value as? AuthState.Authenticated)?.profile ?: return
        _editState.value = EditProfileUiState(
            username = profile.username,
            phone = profile.phone
        )
    }

    fun onEditUsernameChange(value: String) {
        _editState.update { it.copy(username = value, usernameError = null, message = null) }
    }

    fun onEditPhoneChange(value: String) {
        _editState.update { it.copy(phone = value, phoneError = null, message = null) }
    }

    fun saveProfile(onSaved: () -> Unit) {
        val state = _editState.value
        val cleanUser = state.username.trim()
        val cleanPhone = state.phone.replace(Regex("[\\s-]"), "").trim()

        val userErr = when {
            cleanUser.isEmpty() -> "Username wajib diisi."
            cleanUser.length < 3 -> "Username minimal 3 karakter."
            !cleanUser.matches(Regex("^[a-zA-Z0-9_]{3,24}$")) ->
                "Username hanya boleh berisi huruf, angka, dan underscore (_)."
            else -> null
        }

        val phoneErr = when {
            cleanPhone.isEmpty() -> "Nomor HP wajib diisi."
            !cleanPhone.matches(Regex("^\\+?[0-9]{9,15}$")) -> "Format nomor HP tidak valid."
            else -> null
        }

        if (userErr != null || phoneErr != null) {
            _editState.update { it.copy(usernameError = userErr, phoneError = phoneErr) }
            return
        }

        viewModelScope.launch {
            _editState.update { it.copy(isSaving = true, message = null, isError = false) }
            when (val res = authRepository.updateProfile(cleanUser, cleanPhone)) {
                is ActionResult.Success -> {
                    _editState.update {
                        it.copy(isSaving = false, message = res.message, isError = false)
                    }
                    onSaved()
                }
                is ActionResult.Error -> {
                    _editState.update {
                        it.copy(isSaving = false, message = res.message, isError = true)
                    }
                }
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            preferencesRepository.setThemeMode(mode)
        }
    }

    fun setImageQuality(quality: ImageQuality) {
        viewModelScope.launch {
            preferencesRepository.setImageQuality(quality)
        }
    }

    fun logout() {
        viewModelScope.launch {
            authRepository.logout()
        }
    }

    class Factory(
        private val authRepository: AuthRepository,
        private val preferencesRepository: UserPreferencesRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ProfileViewModel(authRepository, preferencesRepository) as T
        }
    }
}
