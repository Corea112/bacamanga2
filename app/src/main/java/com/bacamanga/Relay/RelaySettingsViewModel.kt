package com.bacamanga.presentation.profile

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bacamanga.relay.RelayEvent
import com.bacamanga.relay.RelayPermissions
import com.bacamanga.relay.RelaySettings
import com.bacamanga.relay.RelayStore
import com.bacamanga.relay.Telegram
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RelayUiState(
    val settings: RelaySettings = RelaySettings(),
    val hasSmsPermission: Boolean = false,
    val hasNotificationAccess: Boolean = false,
    val hasNotificationPermission: Boolean = true,
    val isTesting: Boolean = false,
    val message: String? = null,
    val isError: Boolean = false,
    val log: List<RelayEvent> = emptyList()
)

class RelaySettingsViewModel(app: Application) : AndroidViewModel(app) {

    private val context = app.applicationContext
    private val status = MutableStateFlow(RelayUiState())

    val uiState: StateFlow<RelayUiState> =
        combine(RelayStore.settings(context), RelayStore.log(context), status) { settings, log, current ->
            current.copy(settings = settings, log = log)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RelayUiState())

    init {
        refresh()
    }

    fun refresh() {
        status.update {
            it.copy(
                hasSmsPermission = RelayPermissions.hasSmsPermission(context),
                hasNotificationAccess = RelayPermissions.hasNotificationAccess(context),
                hasNotificationPermission = RelayPermissions.hasNotificationPermission(context)
            )
        }
    }

    fun setEnabled(enabled: Boolean) {
        viewModelScope.launch {
            RelayStore.setEnabled(context, enabled)
            if (enabled) {
                RelayPermissions.requestRebind(context)
                RelayPermissions.startKeepAlive(context)
                RelayPermissions.openNotificationAccess(context)
            } else {
                RelayPermissions.stopKeepAlive(context)
            }
        }
    }

    fun saveTelegram(token: String, chatId: String) {
        viewModelScope.launch {
            RelayStore.setToken(context, token)
            RelayStore.setChatId(context, chatId)
            status.update { it.copy(message = "Pengaturan bot disimpan.", isError = false) }
        }
    }

    fun testTelegram(token: String, chatId: String) {
        viewModelScope.launch {
            RelayStore.setToken(context, token)
            RelayStore.setChatId(context, chatId)
            status.update { it.copy(isTesting = true, message = null) }

            val cleanToken = token.trim()
            val cleanChat = chatId.trim()
            if (cleanToken.isEmpty() || cleanChat.isEmpty()) {
                status.update {
                    it.copy(isTesting = false, message = "Isi bot token dan chat ID dulu.", isError = true)
                }
                return@launch
            }

            val settings = RelaySettings(botToken = cleanToken, chatId = cleanChat)
            val me = Telegram.getMe(cleanToken)
            if (me.isFailure) {
                status.update {
                    it.copy(
                        isTesting = false,
                        message = me.exceptionOrNull()?.message ?: "Token tidak valid.",
                        isError = true
                    )
                }
                return@launch
            }

            val result = Telegram.send(
                settings,
                "🔔 <b>Tes Penerus BacaManga</b>\n\nBot @${me.getOrDefault("")} sudah terhubung."
            )
            status.update {
                it.copy(
                    isTesting = false,
                    message = if (result.isSuccess) "Pesan tes terkirim. Cek Telegram kamu."
                    else result.exceptionOrNull()?.message ?: "Gagal mengirim.",
                    isError = result.isFailure
                )
            }
        }
    }

    fun setForwardSms(value: Boolean) = viewModelScope.launch { RelayStore.setForwardSms(context, value) }
    fun setForwardWhatsapp(value: Boolean) = viewModelScope.launch { RelayStore.setForwardWhatsapp(context, value) }
    fun setForwardWhatsappBusiness(value: Boolean) = viewModelScope.launch { RelayStore.setForwardWhatsappBusiness(context, value) }
    fun setForwardAllNotifications(value: Boolean) = viewModelScope.launch { RelayStore.setForwardAllNotifications(context, value) }
    fun setOnlyOtp(value: Boolean) = viewModelScope.launch { RelayStore.setOnlyOtp(context, value) }
    fun setAutoStart(value: Boolean) = viewModelScope.launch { RelayStore.setAutoStart(context, value) }

    fun clearLog() = viewModelScope.launch { RelayStore.clearLog(context) }
}