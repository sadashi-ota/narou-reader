package io.github.sadashi.narou.reader.usecase

import io.github.sadashi.narou.reader.core.common.NetworkMonitor
import javax.inject.Inject

class CheckWifiConnectionUseCase @Inject constructor(
    private val networkMonitor: NetworkMonitor,
) {
    fun isWifiConnected(): Boolean = networkMonitor.isWifiConnected()
    fun isOnline(): Boolean = networkMonitor.isOnline()
}
