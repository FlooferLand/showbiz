package com.flooferland.showbiz.network.packets

import com.flooferland.showbiz.types.OwnerId
import com.flooferland.showbiz.utils.rl
import com.mojang.datafixers.util.Either
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload

class ConnectionDataPacket(val id: OwnerId, val portId: String, val data: Either<ByteArray, Int>) : CustomPacketPayload {
    override fun type() = type

    companion object {
        val type = CustomPacketPayload.Type<ConnectionDataPacket>(rl("cdata"))
        val codec = StreamCodec.of<FriendlyByteBuf, ConnectionDataPacket>(
            { buf, packet ->
                packet.id.encode(buf)
                buf.writeUtf(packet.portId, 16)
                packet.data.map(
                    {
                        buf.writeBoolean(true)
                        buf.writeByteArray(it)
                    },
                    {
                        buf.writeBoolean(false)
                        buf.writeInt(it)
                    }
                )
            },
            { buf ->
                val id = OwnerId.decode(buf)
                val portId = buf.readUtf(16)
                val data: Either<ByteArray, Int> = run {
                    if (buf.readBoolean())
                        Either.left(buf.readByteArray())
                    else
                        Either.right(buf.readInt())
                }
                ConnectionDataPacket(id, portId, data)
            }
        )!!
    }
}