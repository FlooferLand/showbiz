package com.flooferland.showbiz.types.connection.data

import com.flooferland.showbiz.Showbiz
import com.flooferland.showbiz.blocks.base.FacingEntityBlock
import com.flooferland.showbiz.blocks.entities.SpeakerBlockEntity
import com.flooferland.showbiz.network.packets.PlaybackAudioChunkPacket
import com.flooferland.showbiz.network.packets.PlaybackAudioStatePacket
import com.flooferland.showbiz.types.AudioChannel
import com.flooferland.showbiz.types.FriendlyAudioFormat
import com.flooferland.showbiz.types.OwnerId
import com.flooferland.showbiz.types.connection.ConnectionData
import com.flooferland.showbiz.types.connection.ConnectionPort
import com.flooferland.showbiz.types.connection.data.PackedAudioData.Action
import com.flooferland.showbiz.utils.AudioUtils
import com.flooferland.showbiz.utils.BlockUtils
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.phys.Vec3
import java.util.*
import kotlin.jvm.optionals.getOrNull

fun ConnectionPort<PackedAudioData>.sendTrigger(action: Action) {
    data.tempReset()
    data.triggerAction = action
    send()
    data.triggerAction = Action.None
}

data class PackedAudioData(
    var bytes: ByteArray = byteArrayOf(),
    var triggerAction: Action = Action.None,
    val format: FriendlyAudioFormat = FriendlyAudioFormat(),
) : ConnectionData<PackedAudioData>("audio", 0x9e2835) {
    public var chunkId: Int = 0
    private var trackedPlayers = mutableSetOf<UUID>()
    var lead = 0.0

    enum class Action {
        None,
        Pause,
        Unpause,
        Stop
    }

    override fun encode(buf: FriendlyByteBuf) {
        buf.writeEnum(triggerAction)
        format.encode(buf)
    }

    override fun decode(buf: FriendlyByteBuf) {
        triggerAction = buf.readEnum(Action::class.java)
        format.decode(buf)
    }

    override fun tempReset() {
        bytes = byteArrayOf()
    }

    override fun merge(other: PackedAudioData): Boolean {
        bytes = other.bytes.copyOf()
        chunkId = other.chunkId
        lead = other.lead
        triggerAction = other.triggerAction
        return true
    }

    override fun canReach(origin: Vec3, player: ServerPlayer): Boolean =
        player.distanceToSqr(origin) < MAX_DISTANCE_SQR

    // region | Public stuff
    fun tick(level: ServerLevel, ownerId: OwnerId) {
        when {
            triggerAction != Action.None -> broadcastState(level, ownerId)
            bytes.isNotEmpty() -> broadcastAudio(level, ownerId)
        }
    }

    /** Broadcasts the audio to all players in range */
    fun broadcastAudio(level: ServerLevel, ownerId: OwnerId) {
        val blockPos = ownerId.grabBlockPos(level) ?: return
        val pos = ownerId.grabPos(level) ?: return

        val blockEntity = ownerId.asBlock(level)?.grabBlockEntity(level)
        val facing = blockEntity?.blockState?.getOptionalValue(FacingEntityBlock.FACING)?.getOrNull()

        for (player in level.players()) {
            val uuid = player.uuid
            if (!canReach(pos, player)) {
                trackedPlayers -= uuid
                continue
            }

            var transmission = 1f
            if (Showbiz.config.audio.soundPhysics && (Showbiz.playerPrefs[uuid]?.config?.audio?.soundPhysics ?: false)) {
                if (blockEntity is SpeakerBlockEntity) {
                    val from = facing?.let { pos.relative(it, 1.0) } ?: pos
                    transmission = BlockUtils.getTransmission(level, from, player.eyePosition, source = blockPos)
                }

                if (transmission < MIN_TRANSMISSION) {
                    if (trackedPlayers.remove(uuid)) {
                        ServerPlayNetworking.send(player, PlaybackAudioStatePacket(ownerId, playing = false, paused = false))
                    }
                    continue
                }
                trackedPlayers += uuid
            } else if (uuid in trackedPlayers) {
                trackedPlayers -= uuid
            }

            val payload = PlaybackAudioChunkPacket(ownerId, chunkId, bytes, format, lead, transmission)
            ServerPlayNetworking.send(player, payload)
        }
    }
    fun broadcastState(level: ServerLevel, ownerId: OwnerId) {
        for (player in level.players()) {
            val sourcePos = ownerId.grabPos(level) ?: continue
            if (!canReach(sourcePos, player)) continue
            if (!canSendTo(level, ownerId, player) && player.uuid !in trackedPlayers) continue

            val playing = triggerAction != Action.Stop
            val paused = triggerAction == Action.Pause
            val payload = PlaybackAudioStatePacket(ownerId, playing, paused)
            ServerPlayNetworking.send(player, payload)
        }
    }
    fun clear() {
        tempReset()
        chunkId = 0
    }

    fun withChannel(channel: AudioChannel): PackedAudioData {
        if (triggerAction != Action.None || bytes.isEmpty() || !format.stereo) return this
        val bytes = AudioUtils.extract(bytes, format, channel) ?: run {
            Showbiz.log.warn("Failed to extract channel '${channel}'")
            return this
        }
        return copy(bytes = bytes, format = format.copy(stereo = false)).also {
            it.chunkId = chunkId
            it.lead = lead
        }
    }
    // endregion

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as PackedAudioData

        if (chunkId != other.chunkId) return false
        if (!bytes.contentEquals(other.bytes)) return false
        if (triggerAction != other.triggerAction) return false
        if (format != other.format) return false

        return true
    }
    override fun hashCode(): Int {
        var result = chunkId
        result = 31 * result + bytes.contentHashCode()
        result = 31 * result + triggerAction.hashCode()
        result = 31 * result + format.hashCode()
        return result
    }

    companion object {
        val MIN_TRANSMISSION get() = 0.1f
        val MAX_DISTANCE get() = 48f
        val MAX_DISTANCE_SQR get() = MAX_DISTANCE * MAX_DISTANCE
    }
}