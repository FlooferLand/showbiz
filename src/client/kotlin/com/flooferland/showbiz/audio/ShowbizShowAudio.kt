package com.flooferland.showbiz.audio

import com.flooferland.showbiz.ClientPackets
import com.flooferland.showbiz.blocks.entities.ReelToReelBlockEntity
import com.flooferland.showbiz.network.packets.PlaybackAudioChunkPacket
import com.flooferland.showbiz.network.packets.PlaybackAudioStatePacket
import com.flooferland.showbiz.types.OwnerId
import com.flooferland.showbiz.types.connection.data.PackedAudioData
import net.fabricmc.api.EnvType
import net.fabricmc.api.Environment
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientBlockEntityEvents
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.client.player.LocalPlayer
import net.minecraft.sounds.SoundSource

@Environment(EnvType.CLIENT)
object ShowbizShowAudio {
    val sources = mutableMapOf<OwnerId, AudioSource>()
    private var gamePaused = false

    fun isAudioPlayingNear(level: ClientLevel, player: LocalPlayer): Boolean {
        for ((ownerId, source) in sources) {
            val pos = source.position ?: ownerId.grabPos(level) ?: continue
            if (player.distanceToSqr(pos) > PackedAudioData.MAX_DISTANCE_SQR / 2) continue
            if (source.isOpen() && !source.paused) {
                return true
            }
        }
        return false
    }

    fun init() {
        ClientPackets.listen(PlaybackAudioChunkPacket.type) { payload, context ->
            val level = Minecraft.getInstance().level ?: return@listen
            val source = sources.getOrPut(payload.owner) { AudioSource(payload.format, SoundSource.SHOWBIZ_SHOW, payload.owner.grabPos(level)) }
            if (payload.playing) {
                if (!source.isOpen()) source.open()
                source.setTransmission(payload.transmission)
                source.write(payload)
                context.client().execute { AudioSource.startPending() }
            }
        }
        ClientPackets.listen(PlaybackAudioStatePacket.type) { packet, context ->
            val source = sources[packet.ownerId] ?: return@listen
            if (packet.paused != source.paused) {
                if (packet.paused) source.pause() else source.resume()
            }
            if (!packet.playing) {
                source.close()
                sources.remove(packet.ownerId)
            }
        }

        ClientTickEvents.END_CLIENT_TICK.register { client ->
            val level = client.level ?: return@register

            val paused = client.isPaused
            if (paused != gamePaused) {
                gamePaused = paused
                ReelToReelBlockEntity.playbackClockEpoch += 1
                for (source in sources.values) {
                    if (paused) source.pause() else source.resume()
                }
            }

            if (!paused) AudioSource.startPending()
            for ((ownerId, source) in sources) {
                ownerId.grabPos(level)?.let { source.position = it }
                source.tick()
            }
        }

        // Cleanup in case the chunk unloads
        ClientBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register { entity, level ->
            val ownerId = OwnerId.ofEntity(entity)
            val state = sources[ownerId] ?: return@register
            state.close()
            sources.remove(ownerId)
        }
    }
}