package com.flooferland.showbiz.network.packets

import com.flooferland.showbiz.types.OwnerId
import com.flooferland.showbiz.utils.rl
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload

class PlaybackAudioStatePacket(val ownerId: OwnerId, val playing: Boolean, val paused: Boolean) : CustomPacketPayload {
    override fun type() = type

    companion object {
        val type = CustomPacketPayload.Type<PlaybackAudioStatePacket>(rl("audio_state"))
        val codec = StreamCodec.of<FriendlyByteBuf, PlaybackAudioStatePacket>(
            { buf, state ->
                state.ownerId.encode(buf)
                buf.writeBoolean(state.playing)
                buf.writeBoolean(state.paused)
            },
            { buf ->
                val ownerId = OwnerId.decode(buf)
                val playing = buf.readBoolean()
                val paused = buf.readBoolean()
                PlaybackAudioStatePacket(
                    ownerId = ownerId,
                    playing = playing,
                    paused = paused
                )
            }
        )!!
    }
}