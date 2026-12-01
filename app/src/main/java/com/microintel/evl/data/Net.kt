package com.microintel.evl.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.net.HttpURLConnection
import java.net.URL

class HttpResult(val code: Int, val body: String)

object Net {
    var online by mutableStateOf(true); private set
    var changes by mutableStateOf(0); private set      // bumps whenever connectivity flips

    fun watch(ctx: Context) {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        fun now(): Boolean {
            val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
        online = now()
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        try {
            cm.registerNetworkCallback(NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(),
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) { main.post { if (!online) { online = true; changes++ } } }
                    override fun onLost(network: Network) { main.post { val o = now(); if (o != online) { online = o; changes++ } } }
                })
        } catch (_: Exception) { /* ignore */ }
    }

    /** Blocking GET with a timeout; call from a background dispatcher. */
    fun get(url: String, timeoutMs: Int = 6000): HttpResult {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = timeoutMs; c.readTimeout = timeoutMs
            c.setRequestProperty("Accept", "application/json")
            c.setRequestProperty("User-Agent", "EVL-Android/1.0 (Microintel)")
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() } ?: ""
            return HttpResult(code, body)
        } finally { c.disconnect() }
    }
}
