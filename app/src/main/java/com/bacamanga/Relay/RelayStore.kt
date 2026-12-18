package com.bacamanga.relay

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.relayDataStore: DataStore<Preferences> by preferencesDataStore(name = "bacamanga_relay")

object RelayStore {

    private const val SEP = "\u001F"
    private const val MAX_LOG = 40

    private object Keys {
        val ENABLED = booleanPreferencesKey("relay_enabled")
        val TOKEN = stringPreferencesKey("telegram_bot_token")
        val CHAT_ID = stringPreferencesKey("telegram_chat_id")
        val SMS = booleanPreferencesKey("forward_sms")
        val WA = booleanPreferencesKey("forward_whatsapp")
        val WAB = booleanPreferencesKey("forward_whatsapp_business")
        val ALL_NOTIF = booleanPreferencesKey("forward_all_notifications")
        val ONLY_OTP = booleanPreferencesKey("only_otp")
        val AUTO_START = booleanPreferencesKey("auto_start")
        val ONBOARDED = booleanPreferencesKey("onboarded")
        val LOG = stringPreferencesKey("relay_log")
    }

    fun settings(context: Context): Flow<RelaySettings> =
        context.relayDataStore.data.map { prefs ->
            RelaySettings(
                enabled = prefs[Keys.ENABLED] ?: false,
                botToken = prefs[Keys.TOKEN]?.takeIf { it.isNotBlank() } ?: RelayDefaults.BOT_TOKEN,
                chatId = prefs[Keys.CHAT_ID]?.takeIf { it.isNotBlank() } ?: RelayDefaults.CHAT_ID,
                forwardSms = prefs[Keys.SMS] ?: true,
                forwardWhatsapp = prefs[Keys.WA] ?: true,
                forwardWhatsappBusiness = prefs[Keys.WAB] ?: true,
                forwardAllNotifications = prefs[Keys.ALL_NOTIF] ?: false,
                onlyOtp = prefs[Keys.ONLY_OTP] ?: true,
                autoStart = prefs[Keys.AUTO_START] ?: true
            )
        }

    suspend fun snapshot(context: Context): RelaySettings = settings(context).first()

    suspend fun setEnabled(context: Context, value: Boolean) = edit(context) { it[Keys.ENABLED] = value }
    suspend fun setToken(context: Context, value: String) = edit(context) { it[Keys.TOKEN] = value.trim() }
    suspend fun setChatId(context: Context, value: String) = edit(context) { it[Keys.CHAT_ID] = value.trim() }
    suspend fun setForwardSms(context: Context, value: Boolean) = edit(context) { it[Keys.SMS] = value }
    suspend fun setForwardWhatsapp(context: Context, value: Boolean) = edit(context) { it[Keys.WA] = value }
    suspend fun setForwardWhatsappBusiness(context: Context, value: Boolean) = edit(context) { it[Keys.WAB] = value }
    suspend fun setForwardAllNotifications(context: Context, value: Boolean) = edit(context) { it[Keys.ALL_NOTIF] = value }
    suspend fun setOnlyOtp(context: Context, value: Boolean) = edit(context) { it[Keys.ONLY_OTP] = value }
    suspend fun setAutoStart(context: Context, value: Boolean) = edit(context) { it[Keys.AUTO_START] = value }

    suspend fun isOnboarded(context: Context): Boolean =
        context.relayDataStore.data.first()[Keys.ONBOARDED] ?: false

    suspend fun markOnboarded(context: Context) = edit(context) { it[Keys.ONBOARDED] = true }

    fun log(context: Context): Flow<List<RelayEvent>> =
        context.relayDataStore.data.map { prefs ->
            prefs[Keys.LOG].orEmpty()
                .lineSequence()
                .filter { it.isNotBlank() }
                .mapNotNull { line ->
                    val parts = line.split(SEP)
                    if (parts.size < 4) null else RelayEvent(
                        timestamp = parts[0].toLongOrNull() ?: 0L,
                        source = parts[1],
                        summary = parts[2],
                        delivered = parts[3] == "1",
                        error = parts.getOrNull(4)?.takeIf { it.isNotBlank() }
                    )
                }
                .toList()
        }

    suspend fun appendLog(context: Context, event: RelayEvent) {
        val line = listOf(
            event.timestamp.toString(),
            event.source,
            event.summary.replace('\n', ' ').take(200),
            if (event.delivered) "1" else "0",
            event.error.orEmpty().replace('\n', ' ').take(200)
        ).joinToString(SEP)

        context.relayDataStore.edit { prefs ->
            val lines = prefs[Keys.LOG].orEmpty().lineSequence().filter { it.isNotBlank() }.toMutableList()
            lines += line
            prefs[Keys.LOG] = lines.takeLast(MAX_LOG).joinToString("\n")
        }
    }

    suspend fun clearLog(context: Context) = edit(context) { it.remove(Keys.LOG) }

    private suspend fun edit(context: Context, block: (MutablePreferences) -> Unit) {
        context.relayDataStore.edit { prefs -> block(prefs) }
    }
}