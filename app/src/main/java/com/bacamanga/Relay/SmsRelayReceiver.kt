package com.bacamanga.relay

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony

class SmsRelayReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        RelayEngine.init(context)

        parts.groupBy { it.originatingAddress.orEmpty() }.forEach { (address, messages) ->
            val body = messages.joinToString("") { it.messageBody.orEmpty() }
            if (body.isBlank()) return@forEach
            RelayEngine.submit(RelaySource.SMS, address, address, body)
        }
    }
}