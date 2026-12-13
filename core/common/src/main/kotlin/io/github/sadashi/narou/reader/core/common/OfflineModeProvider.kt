package io.github.sadashi.narou.reader.core.common

interface OfflineModeProvider {
    suspend fun isOfflineMode(): Boolean
    fun isOfflineModeBlocking(): Boolean
}
