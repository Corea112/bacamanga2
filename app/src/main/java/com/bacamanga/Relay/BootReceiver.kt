package com.bacamanga.relay

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                RelayEngine.init(context)
                val settings = RelayStore.snapshot(context)
                if (settings.enabled && settings.autoStart) {
                    RelayPermissions.requestRebind(context)
                    RelayPermissions.startKeepAlive(context)
                }
            } finally {
                pending.finish()
            }
        }
    }
}