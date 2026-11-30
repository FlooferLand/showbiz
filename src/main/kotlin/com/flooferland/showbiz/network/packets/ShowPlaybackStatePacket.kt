package com.flooferland.showbiz.network.packets

import com.flooferland.showbiz.utils.rl
import net.minecraft.core.BlockPos
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload

class ShowPlaybackStatePacket(val blockPos: BlockPos, val playing: Boolean, val paused: Boolean, val seek: Double, val loudness: Float) : CustomPacketPayload {
    override fun type() = type

    companion object {
        val type = CustomPacketPayload.Type<ShowPlaybackStatePacket>(rl("show_state"))
        val codec = StreamCodec.of<FriendlyByteBuf, ShowPlaybackStatePacket>(
            { buf, state ->
                buf.writeBlockPos(state.blockPos)
                buf.writeBoolean(state.playing)
                buf.writeBoolean(state.paused)
                buf.writeDouble(state.seek)
                buf.writeFloat(state.loudness)
            },
            { buf ->
                val blockPos = buf.readBlockPos()
                val playing = buf.readBoolean()
                val paused = buf.readBoolean()
                val seek = buf.readDouble()
                val loudness = buf.readFloat()
                ShowPlaybackStatePacket(
                    blockPos = blockPos,
                    playing = playing,
                    paused = paused,
                    seek = seek,
                    loudness = loudness
                )
            }
        )!!
    }
}