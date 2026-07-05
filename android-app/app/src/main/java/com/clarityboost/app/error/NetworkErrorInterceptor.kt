package com.clarityboost.app.error

import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

class NetworkErrorInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val response = try {
            chain.proceed(request)
        } catch (e: Exception) {
            val sanitizedUrl = request.url.newBuilder().apply {
                if (request.url.queryParameter("token") != null) setQueryParameter("token", "REDACTED")
                if (request.url.queryParameter("key") != null) setQueryParameter("key", "REDACTED")
            }.build()
            AppLogger.e("Network", "Request failed: $sanitizedUrl", e)
            throw AppError.NetworkError("Network request failed", null)
        }

        if (!response.isSuccessful) {
            val sanitizedUrl = request.url.newBuilder().apply {
                if (request.url.queryParameter("token") != null) setQueryParameter("token", "REDACTED")
                if (request.url.queryParameter("key") != null) setQueryParameter("key", "REDACTED")
            }.build()
            
            AppLogger.e("Network", "HTTP Error ${response.code}: $sanitizedUrl")
            
            throw when (response.code) {
                401 -> AppError.AuthError(AuthErrorType.SESSION_EXPIRED)
                429 -> AppError.NetworkError("Too many requests, please wait.", 429)
                in 500..599 -> AppError.NetworkError("Server error, try again later.", response.code)
                else -> AppError.NetworkError("HTTP Error ${response.code}", response.code)
            }
        }
        
        return response
    }
}
