package io.github.sadashi.narou.reader.core.common

interface NetworkMonitor {
    fun isWifiConnected(): Boolean
    fun isOnline(): Boolean
}
