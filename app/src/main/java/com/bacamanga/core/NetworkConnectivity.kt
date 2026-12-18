package com.bacamanga.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build

interface NetworkConnectivity {
    fun isInternetAvailable(): Boolean
}

class AndroidNetworkConnectivity(context: Context) : NetworkConnectivity {
    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    override fun isInternetAvailable(): Boolean {
        val cm = connectivityManager ?: return true
        val activeNetwork = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(activeNetwork) ?: return false
        val hasInternet = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val notSuspended = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED)
        } else {
            true
        }
        // Avoid requiring NET_CAPABILITY_VALIDATED strictly, as some Android OEMs/VPNs/Private DNS
        // report valid=false temporarily despite working internet access.
        return hasInternet && notSuspended
    }
}
