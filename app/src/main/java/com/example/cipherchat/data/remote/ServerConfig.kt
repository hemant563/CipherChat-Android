package com.example.cipherchat.data.remote

import com.example.cipherchat.BuildConfig

object ServerConfig {
    @Volatile
    var customBaseUrl: String? = null

    @Volatile
    var customSocketUrl: String? = null

    fun getBaseUrl(): String {
        val custom = customBaseUrl
        if (!custom.isNullOrBlank()) {
            return if (custom.endsWith("/")) custom else "$custom/"
        }
        return BuildConfig.BASE_URL
    }

    fun getSocketUrl(): String {
        val custom = customSocketUrl
        if (!custom.isNullOrBlank()) {
            return custom.trimEnd('/')
        }
        return BuildConfig.SOCKET_URL
    }
}
