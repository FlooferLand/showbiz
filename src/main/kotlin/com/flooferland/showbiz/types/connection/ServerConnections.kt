package com.flooferland.showbiz.types.connection

import com.flooferland.showbiz.Showbiz
import com.flooferland.showbiz.network.packets.UpdateConnectionsPacket
import com.flooferland.showbiz.registry.ModItems
import com.flooferland.showbiz.types.OwnerId
import com.flooferland.showbiz.utils.MainClientBridge
import com.flooferland.showbiz.utils.copy
import com.google.common.math.IntMath.pow
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.server.level.ServerLevel
import net.minecraft.util.CommonColors
import net.minecraft.world.entity.player.Player
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.entity.BlockEntityType
import net.minecraft.world.phys.Vec3
import java.util.*

// TODO: Fix Reel-To-Reel's connections somehow remaining even after it's destroyed
// TODO: Add connection support for multiple levels/dimensions

/** Server-only object for handling entity connections/links (See the client-side object -> ClientConnections) */
object ServerConnections {
    val loaded = mutableListOf<IConnectable>()
    val points = mutableMapOf<OwnerId, MutableList<Point>>()

    val sentHashes = mutableMapOf<UUID, MutableSet<Int>>()

    var totalByteSize = 0L

    const val CLIENT_UPDATE_INTERVAL = 10L // ticks
    final val MAX_VIEW_DISTANCE_SQR = pow(32, 2)

    fun loadEntity(connectable: Any, level: Level) {
        if (level.dimension() != Level.OVERWORLD) return
        if (connectable !is IConnectable) return
        loaded += connectable
    }
    fun unloadEntity(connectable: Any, level: Level) {
        if (level.dimension() != Level.OVERWORLD) return
        if (connectable !is IConnectable) return
        loaded -= connectable

        val id = OwnerId.of(connectable) ?: return
        points -= id
        val packet = UpdateConnectionsPacket(id, emptyList())
        level.server?.playerList?.players?.forEach { ServerPlayNetworking.send(it, packet) }
    }
    fun broadcastUpdate(id: OwnerId, level: ServerLevel) {
        val points = points[id]?.map { it.copy(connections = it.connections.toMutableList()) } ?: return
        val server = level.server
        val connectable = id.grabConnectable(level)
        val centerPos = connectable?.grabCenterPos() ?: Vec3.ZERO

        for (player in server.playerList.players) {
            if (!canDisplayConnections(player)) continue
            if (connectable == null || player.distanceToSqr(centerPos) < MAX_VIEW_DISTANCE_SQR) {
                ServerPlayNetworking.send(player, UpdateConnectionsPacket(id, points))
            }
        }
    }

    fun register() {
        ServerEntityEvents.ENTITY_LOAD.register { entity, level -> loadEntity(entity, level) }
        ServerEntityEvents.ENTITY_UNLOAD.register { blockEntity, level -> unloadEntity(blockEntity, level) }
        ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register { entity, level -> loadEntity(entity, level) }
        ServerBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register { blockEntity, level -> unloadEntity(blockEntity, level) }

        ServerTickEvents.END_WORLD_TICK.register { level ->
            if (level.dimension() != Level.OVERWORLD) return@register
            val canLogDev = false // Showbiz.log.isDebugEnabled && level.gameTime % 5.secsToTicks() == 0L

            val queued = mutableListOf<IConnectable>()
            for (connectable in loaded.copy()) {
                val manager = connectable.connectionManager
                val id = OwnerId.of(connectable) ?: continue

                val points = mutableListOf<Point>()
                var index = 0

                val total = manager.inputs.size + manager.outputs.size
                manager.inputs.keys.sorted().forEach { key -> points += Point(index++, total, key, PointType.Input) }
                manager.outputs.keys.sorted().forEach { key -> points += Point(index++, total, key, PointType.Output) }

                ServerConnections.points[id] = points
                queued += connectable

                // Checking that I didn't forget to use the save/load functions of ConnectionManager
                if (canLogDev && connectable is BlockEntity) {
                    val tag = connectable.saveCustomOnly(level.registryAccess())
                    connectable.loadCustomOnly(tag, level.registryAccess())
                    val blockId = BlockEntityType.getKey(connectable.type)?.path
                    if (!manager.saveCalled)
                        Showbiz.log.error("${ServerConnections::class.simpleName}: Forgot to add the save function to the '$blockId' block")
                    if (!manager.loadCalled)
                        Showbiz.log.error("${ServerConnections::class.simpleName}: Forgot to add the load function to the '$blockId' block")
                }
            }
            for (connectable in queued) {
                updateConnections(connectable)
            }

            // Sending a packet to the client while they hold the wand
            if (level.gameTime % CLIENT_UPDATE_INTERVAL == 0L) {
                for (connectable in queued) OwnerId.of(connectable)?.let { broadcastUpdate(it, level) }
            }

            if (canLogDev) {
                for (connectable in loaded.toList()) {
                    if (connectable !is BlockEntity) continue
                    val state = level.getBlockState(connectable.blockPos)
                    if (state.isAir || level.getBlockEntity(connectable.blockPos) != connectable) {
                        Showbiz.log.error("Connection block has no block entity! Make sure you call the parent onRemove function")
                        loaded -= connectable
                    }
                }
            }

            reportByteSize(totalByteSize)
            totalByteSize = 0L

            if (level.gameTime % 20 == 0L) {
                sentHashes.clear()
            }
        }
    }

    private fun reportByteSize(byteSize: Long) {
        MainClientBridge.reportServerConnectionSize(byteSize)
    }

    fun updateConnections(connectable: IConnectable) {
        val manager = connectable.connectionManager

        val id = OwnerId.of(connectable)
        val level = connectable.grabLevel()

        // Clearing invalid listeners
        if (level != null && level is ServerLevel && level.gameTime > 100L) {
            for ((_, port) in manager.outputs) {
                port.removeListeners { listener -> listener.isRemovedEntityWorkaround(level) }
            }
        }

        // Cleaning connections
        val points = points[id] ?: return
        points.forEach { it.connections.clear() }

        // Adding listeners from the other side
        for ((portId, port) in manager.outputs) {
            val fromIndex = points.indexOfFirst { it.id == portId && it.type == PointType.Output }
            if (fromIndex == -1) continue

            for (listenerId in port.readListeners()) {
                val otherPoints = ServerConnections.points[listenerId] ?: continue
                val otherPoint = otherPoints.firstOrNull { it.id == portId && it.type == PointType.Input } ?: continue
                points[fromIndex].connections += Connection(listenerId, otherPoint)
                points[fromIndex].color = port.data.color
                points[fromIndex].connected = true
                otherPoint.color = port.data.color
                otherPoint.connected = true
            }
        }
    }

    fun canDisplayConnections(player: Player) =
        player.isHolding(ModItems.Wand.item)

    enum class PointType { Input, Output }
    data class Connection(val id: OwnerId, val point: Point) {
        companion object {
            fun encode(buf: FriendlyByteBuf, connection: Connection) {
                connection.id.encode(buf)
                Point.encode(buf, connection.point, shallow = true)
            }
            fun decode(buf: FriendlyByteBuf): Connection = Connection(
                id = OwnerId.decode(buf),
                point = Point.decode(buf, shallow = true)
            )
        }
    }
    data class Point(val index: Int, val pointCount: Int, val id: String, val type: PointType, var color: Int = CommonColors.WHITE, var connected: Boolean = false, val connections: MutableList<Connection> = mutableListOf()) {
        companion object {
            fun encode(buf: FriendlyByteBuf, point: Point, shallow: Boolean = false) {
                buf.writeInt(point.index)
                buf.writeInt(point.pointCount)
                buf.writeUtf(point.id)
                buf.writeEnum(point.type)
                buf.writeInt(point.color)
                buf.writeBoolean(point.connected)
                if (!shallow) buf.writeCollection(point.connections, Connection::encode)
            }
            fun decode(buf: FriendlyByteBuf, shallow: Boolean = false): Point = Point(
                index = buf.readInt(),
                pointCount = buf.readInt(),
                id = buf.readUtf(),
                type = buf.readEnum(PointType::class.java),
                color = buf.readInt(),
                connected = buf.readBoolean(),
                connections = if (!shallow) buf.readList(Connection::decode) else mutableListOf()
            )
        }
    }
}