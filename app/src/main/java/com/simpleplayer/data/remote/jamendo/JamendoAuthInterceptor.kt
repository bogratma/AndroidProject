package com.simpleplayer.data.remote.jamendo

import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Response

internal class JamendoAuthInterceptor(
    private val baseUrl: HttpUrl,
    private val clientId: String,
    private val bearerToken: () -> String?
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val url = request.url
        if (url.host != baseUrl.host || url.port != baseUrl.port || url.scheme != baseUrl.scheme) {
            return chain.proceed(request)
        }

        val authorizedUrl = url.newBuilder().addQueryParameter("client_id", clientId).build()
        val authorizedRequest = request.newBuilder().url(authorizedUrl)
        bearerToken()?.takeIf(String::isNotBlank)?.let { token ->
            authorizedRequest.header("Authorization", "Bearer $token")
        }
        return chain.proceed(authorizedRequest.build())
    }
}
