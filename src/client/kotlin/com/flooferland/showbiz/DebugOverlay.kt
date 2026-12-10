package com.flooferland.showbiz

import com.flooferland.showbiz.types.ClientConnections
import com.flooferland.showbiz.types.connection.ServerConnections
import com.flooferland.showbiz.types.updateindicator.DevUpdateIndicator.Companion.isEnabled
import com.flooferland.showbiz.utils.Extensions.bytesToFriendlySize
import net.minecraft.client.Minecraft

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
        val player = Minecraft.getInstance()?.player ?: return emptyList()

        val list = mutableListOf<String>()

        if (lastServerByteSize != -1L) {
            list += "Server connection data: ${lastServerByteSize.bytesToFriendlySize()}"
        }
        list += "Received connection packets: ${lastClientByteSize.bytesToFriendlySize()}"
        list += "Connection hashes: ${ClientConnections.data.size}C ${ServerConnections.sentHashes[player.uuid]?.size ?: 0}S"

        return list.map { "[Showbiz] $it" }
    }
}