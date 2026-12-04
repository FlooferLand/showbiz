package com.flooferland.showbiz.network.packets

import com.flooferland.showbiz.types.FriendlyAudioFormat
import com.flooferland.showbiz.types.OwnerId
import com.flooferland.showbiz.utils.rl
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload

class PlaybackAudioChunkPacket(val owner: OwnerId, val chunkId: Int, val audioChunk: ByteArray, val format: FriendlyAudioFormat, val lead: Double = 0.0, val transmission: Float = 0f) : CustomPacketPayload {
    override fun type() = type

    val playing = audioChunk.isNotEmpty()

    companion object {
        val type = CustomPacketPayload.Type<PlaybackAudioChunkPacket>(rl("audio_show_data"))
        val codec = StreamCodec.of<FriendlyByteBuf, PlaybackAudioChunkPacket>(
            { buf, chunk ->
                chunk.owner.encode(buf)
                buf.writeInt(chunk.chunkId)
                buf.writeInt(chunk.audioChunk.size)
                buf.writeByteArray(chunk.audioChunk)
                FriendlyAudioFormat.codec.encode(buf, chunk.format)
                buf.writeDouble(chunk.lead)
                buf.writeFloat(chunk.transmission)
            },
            { buf ->
                val ownerId = OwnerId.decode(buf)
                val chunkId = buf.readInt()
                val audioChunk = buf.readByteArray(buf.readInt())
                val format = FriendlyAudioFormat.codec.decode(buf)
                val lead = buf.readDouble()
                val transmission = buf.readFloat()
                PlaybackAudioChunkPacket(
                    owner = ownerId,
                    chunkId = chunkId,
                    audioChunk = audioChunk,
                    format = format,
                    lead = lead,
                    transmission = transmission
                )
            }
        )!!
    }
}