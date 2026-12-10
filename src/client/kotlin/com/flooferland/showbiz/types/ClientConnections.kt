package com.flooferland.showbiz.types

import com.flooferland.showbiz.ClientPackets
import com.flooferland.showbiz.DebugOverlay
import com.flooferland.showbiz.Showbiz
import com.flooferland.showbiz.network.packets.ConnectionDataPacket
import com.flooferland.showbiz.network.packets.UpdateConnectionsPacket
import com.flooferland.showbiz.types.connection.ServerConnections
import com.flooferland.showbiz.types.connection.ServerConnections.CLIENT_UPDATE_INTERVAL
import com.flooferland.showbiz.types.connection.ServerConnections.MAX_VIEW_DISTANCE_SQR
import com.flooferland.showbiz.types.connection.ServerConnections.Point
import com.flooferland.showbiz.types.updateindicator.DevUpdateIndicator
import com.flooferland.showbiz.types.updateindicator.IDevUpdateIndicator
import io.netty.buffer.Unpooled
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents
import net.minecraft.client.Minecraft
import net.minecraft.network.FriendlyByteBuf
import java.util.*

object ClientConnections {
    val entries = mutableMapOf<OwnerId, MutableList<Point>>()
    val links = mutableMapOf<OwnerId, Set<OwnerId>>()
    val data = WeakHashMap<Int, ByteArray>()

    var ticksSincePing = 0
    var totalByteSize = 0L

    fun remove(id: OwnerId) {
        entries -= id
        links -= id
    }

    private fun reportByteSize(byteSize: Long) {
        DebugOverlay.reportClientConnectionSize(byteSize)
    }

    fun register() {
        ClientPackets.listen(UpdateConnectionsPacket.type) { packet, _ ->
            if (packet.points.isEmpty()) remove(packet.id) else {
                entries[packet.id] = packet.points.toMutableList()
                links[packet.id] = packet.points.flatMapTo(hashSetOf()) { point -> point.connections.map { it.id } }
            }
            ticksSincePing = 0
        }

        ClientPackets.listen(ConnectionDataPacket.type) { packet, ctx ->
            val level = Minecraft.getInstance().level ?: return@listen
            val connectable = packet.id.grabConnectable(level) ?: return@listen
            val port = connectable.connectionManager.inputs[packet.portId] ?: return@listen

            val data = run {
                if (packet.data != null) {
                    totalByteSize += packet.data?.size ?: 0
                    if (Showbiz.config.other.cacheConnections)
                        data[packet.hash] = packet.data
                    packet.data
                } else {
                    data[packet.hash]
                }
            } ?: return@listen

            val buf = FriendlyByteBuf(Unpooled.wrappedBuffer(data))
            port.data.decode(buf)
            buf.release()

            if (DevUpdateIndicator.isEnabled()) {
                val owner = port.owner
                if (level.isClientSide && owner is IDevUpdateIndicator) {
                    owner.devUpdateIndicator.connection(data)
                }
            }
        }

        ClientPlayConnectionEvents.DISCONNECT.register { listener, minecraft ->
            entries.clear()
            links.clear()
        }

        ClientTickEvents.END_WORLD_TICK.register { level ->
            val player = Minecraft.getInstance()?.player ?: return@register

            // Debugging
            reportByteSize(totalByteSize)
            totalByteSize = 0L

            if (ServerConnections.canDisplayConnections(player)) {
                // Clearing loose connections
                ticksSincePing += 1
                if (ticksSincePing > CLIENT_UPDATE_INTERVAL - 2) {
                    for (ownerId in entries.keys.toList()) {
                        if (!ownerId.isLoaded(level)) continue
                        val pos = ownerId.grabPos(level) ?: continue
                        if (player.distanceToSqr(pos) > MAX_VIEW_DISTANCE_SQR)
                            remove(ownerId)
                    }
                    ticksSincePing = 0
                }
            }
        }
    }
}