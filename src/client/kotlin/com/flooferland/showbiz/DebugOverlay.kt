package com.flooferland.showbiz

import com.flooferland.showbiz.types.updateindicator.DevUpdateIndicator.Companion.isEnabled
import com.flooferland.showbiz.utils.Extensions.bytesToFriendlySize

object DebugOverlay {
    private var lastClientByteSize = -1L
    private var lastServerByteSize = -1L

    fun reportClientConnectionSize(byteSize: Long) {
        lastClientByteSize = byteSize
    }
    fun reportServerConnectionSize(byteSize: Long) {
        lastServerByteSize = byteSize
    }

    // Called from a mixin
    @JvmStatic
    fun getGameInformation(): List<String> {
        if (!isEnabled()) return emptyList()
        val list = mutableListOf<String>()

        if (lastServerByteSize != -1L) {
            list += "Sent connection packets: ${lastServerByteSize.bytesToFriendlySize()}"
        }
        list += "Received connection packets: ${lastClientByteSize.bytesToFriendlySize()}"

        return list.map { "[Showbiz] $it" }
    }
}