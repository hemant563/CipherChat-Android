package com.example.cipherchat.data.remote

import android.content.Context
import com.example.cipherchat.data.local.TokenManager
import com.example.cipherchat.data.model.RefreshTokenRequest
import com.google.gson.Gson
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object RetrofitClient {

    private fun getBaseUrl(): String = ServerConfig.getBaseUrl()

    @Volatile
    private var apiServiceInstance: ApiService? = null

    fun getApiService(context: Context): ApiService {
        return apiServiceInstance ?: synchronized(this) {
            apiServiceInstance ?: createApiService(context.applicationContext).also {
                apiServiceInstance = it
            }
        }
    }

    private fun createApiService(context: Context): ApiService {
        val tokenManager = TokenManager.getInstance(context)

        val loggingInterceptor = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        }

        val authInterceptor = Interceptor { chain ->
            val requestBuilder = chain.request().newBuilder()
            val token = tokenManager.getAccessToken()
            if (!token.isNullOrBlank()) {
                requestBuilder.header("Authorization", "Bearer $token")
            }
            chain.proceed(requestBuilder.build())
        }

        val tokenAuthenticator = Authenticator { _, response ->
            if (response.code == 401) {
                val refreshToken = tokenManager.getRefreshToken()
                if (!refreshToken.isNullOrBlank()) {
                    val refreshResponse = try {
                        val client = OkHttpClient()
                        val gson = Gson()
                        val jsonBody = gson.toJson(RefreshTokenRequest(refreshToken))
                        val mediaType = "application/json".toMediaTypeOrNull()
                        val request = Request.Builder()
                            .url("${getBaseUrl()}auth/refresh-token")
                            .post(jsonBody.toRequestBody(mediaType))
                            .build()

                        client.newCall(request).execute()
                    } catch (e: Exception) {
                        null
                    }

                    if (refreshResponse != null && refreshResponse.isSuccessful) {
                        val responseBody = refreshResponse.body?.string()
                        val authResp = try {
                            Gson().fromJson(responseBody, com.example.cipherchat.data.model.AuthResponse::class.java)
                        } catch (e: Exception) {
                            null
                        }

                        if (authResp?.accessToken != null && authResp.refreshToken != null) {
                            tokenManager.updateTokens(authResp.accessToken, authResp.refreshToken)
                            return@Authenticator response.request.newBuilder()
                                .header("Authorization", "Bearer ${authResp.accessToken}")
                                .build()
                        }
                    }
                }
            }
            null
        }

        val okHttpClient = OkHttpClient.Builder()
            .addInterceptor(authInterceptor)
            .addInterceptor(loggingInterceptor)
            .authenticator(tokenAuthenticator)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()

        return Retrofit.Builder()
            .baseUrl(getBaseUrl())
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ApiService::class.java)
    }
}
