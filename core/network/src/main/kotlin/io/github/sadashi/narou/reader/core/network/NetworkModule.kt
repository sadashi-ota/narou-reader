package io.github.sadashi.narou.reader.core.network

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.sadashi.narou.reader.core.common.OfflineModeProvider
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Named
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class NetworkBindModule {
    @Binds
    @Singleton
    abstract fun bindNarouNetworkDataSource(
        impl: OkHttpNarouNetworkDataSource,
    ): NarouNetworkDataSource
}

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(
        offlineModeProvider: OfflineModeProvider,
    ): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(OfflineModeInterceptor(offlineModeProvider))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    @Provides
    @Named("narouApiBaseUrl")
    fun provideNarouApiBaseUrl(): String = "https://api.syosetu.com/novelapi/api/"

    @Provides
    @Named("narouWebBaseUrl")
    fun provideNarouWebBaseUrl(): String = "https://ncode.syosetu.com/"
}
