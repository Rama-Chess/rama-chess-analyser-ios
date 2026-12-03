package com.ramachess.app.data.remote

import okhttp3.Interceptor
import okhttp3.Response

/** Rama Chess Analyser has no account: requests go out as they are. */
object AuthInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response = chain.proceed(chain.request())
}
