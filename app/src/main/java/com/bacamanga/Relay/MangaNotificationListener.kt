package com.bacamanga.relay

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class MangaNotificationListener : NotificationListenerService() {

    private val labelCache = HashMap<String, String>()

    override fun onListenerConnected() {
        super.onListenerConnected()
        RelayEngine.init(applicationContext)
        RelayPermissions.startKeepAlive(applicationContext)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn?.notification ?: return
        if (sbn.packageName == packageName) return
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

        val source = when (sbn.packageName) {
            WHATSAPP_PACKAGE -> RelaySource.WHATSAPP
            WHATSAPP_BUSINESS_PACKAGE -> RelaySource.WHATSAPP_BUSINESS
            else -> RelaySource.NOTIFICATION
        }
        if (source == RelaySource.NOTIFICATION && !RelayEngine.cached.forwardAllNotifications) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()
            ?: ""

        var body = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
            ?.takeIf { it.isNotBlank() }
            ?.let { body = it }
        if (body.isBlank()) {
            extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
                ?.joinToString("\n") { it.toString() }
                ?.takeIf { it.isNotBlank() }
                ?.let { body = it }
        }
        if (title.isBlank() && body.isBlank()) return

        val label = when (source) {
            RelaySource.WHATSAPP -> "WhatsApp"
            RelaySource.WHATSAPP_BUSINESS -> "WhatsApp Business"
            else -> appLabel(sbn.packageName)
        }
        RelayEngine.submit(source, label, title, body)
    }

    private fun appLabel(pkg: String): String = labelCache.getOrPut(pkg) {
        runCatching {
            val pm = packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault(pkg)
    }

    companion object {
        const val WHATSAPP_PACKAGE = "com.whatsapp"
        const val WHATSAPP_BUSINESS_PACKAGE = "com.whatsapp.w4b"
    }
}