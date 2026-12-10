package com.flooferland.showbiz.types.connection

import com.flooferland.showbiz.Showbiz
import com.flooferland.showbiz.network.packets.ConnectionDataPacket
import com.flooferland.showbiz.registry.ModConfig
import com.flooferland.showbiz.types.IPacketable
import com.flooferland.showbiz.types.IUnsafeCompoundable
import com.flooferland.showbiz.types.OwnerId
import com.flooferland.showbiz.utils.Extensions.getCompoundOrNull
import com.flooferland.showbiz.utils.Extensions.getLongArrayOrNull
import com.flooferland.showbiz.utils.Extensions.getPlayersTracking
import com.flooferland.showbiz.utils.Extensions.getUUIDOrNull
import com.flooferland.showbiz.utils.Extensions.markDirtyNotifyAll
import com.flooferland.showbiz.utils.Extensions.removeIfPresent
import com.mojang.datafixers.util.Either
import io.netty.buffer.Unpooled
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking
import net.minecraft.core.BlockPos
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.Entity
import net.minecraft.world.level.block.entity.BlockEntity
import org.jetbrains.annotations.NotNull

enum class PortDirection {
    In, Out, Both;
}

// NOTE: In order not to replace 'data', could have a separate 'receivedData' field that external ports set,
//       and the port's 'react' can manually/automatically handle merging it into 'data'. Best of both worlds.

data class ConnectionPort<T: ConnectionData<T>>(val owner: IConnectable, val id: String, val initData: T, val direction: PortDirection, val autoUseReceived: Boolean = true, val react: ConnectionPort<T>.(T) -> Unit = {}) : IUnsafeCompoundable, IPacketable {
    val name: String get() = "${owner::class.java.name}:$id(${direction.name.firstOrNull()})"
    @NotNull var data: T = initData
    @NotNull var dataReceived: T = initData

    private var listeners = hashSetOf<OwnerId>()

    init {
        when (direction) {
            PortDirection.In -> owner.connectionManager.addInput(this)
            PortDirection.Out -> owner.connectionManager.addOutput(this)
            PortDirection.Both -> {
                owner.connectionManager.addInput(this)
                owner.connectionManager.addOutput(this)
            }
        }
    }

    fun hasListeners(): Boolean = listeners.isNotEmpty()
    fun readListeners(): HashSet<OwnerId> = listeners
    fun removeListeners(block: (OwnerId) -> Boolean) {
        if (direction == PortDirection.In) Showbiz.log.warn("Port $name is an input port. Failed to remove listeners")
        val removedList = mutableSetOf<OwnerId>()
        val anyRemoved = listeners.removeIf {
            if (!block(it)) return@removeIf false
            removedList.add(it)
            true
        }
        if (anyRemoved) {
            owner.connectionChanged()
            val level = owner.grabLevel() ?: return
            removedList.forEach { it.grabConnectable(level)?.connectionChanged() }
        }
    }

    /** Binds [listening] to this port on the current block */
    fun <L> bindListener(listening: L): Boolean where L: IConnectable {
        if (direction == PortDirection.In) {
            Showbiz.log.warn("Something tried to listen to port '$name', yet this port is an input port.")
            return false
        }
        if (listening.connectionManager.inputs[id] == null) {
            Showbiz.log.warn("'${listening::class.java.name}' has no input port '${id}' for output '$name'")
            return false
        }

        val id = OwnerId.of(listening)
        if (id != null) listeners.add(id)

        owner.connectionChanged()
        listening.connectionChanged()
        (owner as? BlockEntity)?.markDirtyNotifyAll()
        (listening as? BlockEntity)?.markDirtyNotifyAll()

        val ownerId = OwnerId.of(owner)
        (listening.grabLevel() as? ServerLevel)?.let {
            ServerConnections.updateConnections(owner)
            if (ownerId != null) ServerConnections.broadcastUpdate(ownerId, it)
            if (id != null) ServerConnections.broadcastUpdate(id, it)
        }
        return true
    }

    @Throws
    override fun saveOrThrow(tag: CompoundTag) {
        // Saving listeners
        if (direction != PortDirection.In) {
            val blocksPositions = listeners.mapNotNull { (it as? OwnerId.BlockId)?.blockPos }
            tag.putLongArray("listener_blocks", blocksPositions.map { it.asLong() })

            val entityUuids = listeners.mapNotNull { (it as? OwnerId.EntityId)?.entityUuid }
            tag.put("listener_entities", CompoundTag().also {
                it.putInt("count", entityUuids.size)
                entityUuids.forEachIndexed { i, uuid -> it.putUUID(i.toString(), uuid) }
            })

            tag.removeIfPresent("listeners")
        }
    }

    @Throws
    override fun loadOrThrow(tag: CompoundTag) {
        listeners.clear()

        // Loading listeners
        if (direction != PortDirection.In) {
            tag.getLongArrayOrNull("listeners")?.let { listeners.addAll(it.map { pos -> OwnerId.of(BlockPos.of(pos)) }) }
            tag.getLongArrayOrNull("listener_blocks")?.let { listeners.addAll(it.map { pos -> OwnerId.of(BlockPos.of(pos)) }) }
            tag.getCompoundOrNull("listener_entities")?.let { tag ->
                val size = tag.getInt("count")
                for (i in 0 until size) {
                    val uuid = tag.getUUIDOrNull(i.toString()) ?: continue
                    listeners.add(OwnerId.of(uuid))
                }
            }
        }
    }

    override fun encode(buf: FriendlyByteBuf) {
        data.encode(buf)
        dataReceived.encode(buf)
    }

    override fun decode(buf: FriendlyByteBuf) {
        data.decode(buf)
        dataReceived.decode(buf)
    }

    /** Sends the current data through this port and notifies the listeners */
    fun send(data: T? = null, transform: (IConnectable, T) -> T = { _, data -> data }) {
        val level = owner.grabLevel() ?: return
        val data = data ?: this.data

        @Suppress("UNCHECKED_CAST")
        listeners.forEach { ownerId ->
            val connectable = ownerId.grabConnectable(level) ?: return@forEach
            val listener = connectable.connectionManager.inputs[id] as? ConnectionPort<T> ?: return@forEach
            val data = transform(connectable, data)
            val bytes = (level as? ServerLevel)?.let { encodeData(data) }
            ServerConnections.totalByteSize += bytes?.size ?: 0

            listener.dataReceived = data // ref
            if (listener.autoUseReceived) {
                listener.data = listener.dataReceived
            }

            runCatching {
                val owner = listener.owner
                if (owner.grabLevel() == null || owner.grabRemoved()) return@runCatching
                listener.react(listener, listener.dataReceived)
            }.onFailure { Showbiz.log.error("Failed to call react on listener", it) }

            if (level is ServerLevel && bytes != null) {
                val hash = data.hashCode()
                for (player in playersAffected(level, connectable)) {
                    if (!data.canReach(connectable.grabCenterPos() ?: continue, player)) continue
                    if (!data.canSendTo(ownerId, player)) continue
                    val shouldCache = Showbiz.playerPrefs[player.uuid]?.config?.other?.cacheConnections ?: ModConfig.default.other.cacheConnections

                    val sentHashes = if (shouldCache) ServerConnections.sentHashes.getOrPut(player.uuid) { mutableSetOf() } else mutableSetOf()
                    val payload = run {
                        if (shouldCache && hash in sentHashes) {
                            ConnectionDataPacket(ownerId, id, Either.right(hash))
                        } else {
                            if (shouldCache) sentHashes += hash
                            ConnectionDataPacket(ownerId, id, Either.left(bytes))
                        }
                    }
                    ServerPlayNetworking.send(player, payload)
                }
            }
        }
    }

    fun encodeData(): ByteArray = encodeData(data)
    private fun encodeData(data: T): ByteArray {
        val buf = FriendlyByteBuf(Unpooled.buffer())
        data.encode(buf)
        return ByteArray(buf.readableBytes()).also { buf.readBytes(it); buf.release() }
    }

    fun playersAffected(level: ServerLevel, target: IConnectable): Collection<ServerPlayer> = when (target) {
        is BlockEntity -> level.getPlayersTracking(target)
        is Entity -> level.getPlayersTracking(target)
        else -> emptyList()
    }
}