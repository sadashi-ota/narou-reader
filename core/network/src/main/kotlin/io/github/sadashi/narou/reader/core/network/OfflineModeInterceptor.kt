package io.github.sadashi.narou.reader.core.network

import io.github.sadashi.narou.reader.core.common.OfflineModeProvider
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

class OfflineModeException(
    message: String = "オフラインモードがONのため通信できません",
) : IOException(message)

class OfflineModeInterceptor(
    private val offlineModeProvider: OfflineModeProvider,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        if (offlineModeProvider.isOfflineModeBlocking()) {
            throw OfflineModeException()
        }
        return chain.proceed(chain.request())
    }
}
