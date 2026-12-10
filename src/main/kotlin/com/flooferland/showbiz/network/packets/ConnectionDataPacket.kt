package com.flooferland.showbiz.network.packets

import com.flooferland.showbiz.types.OwnerId
import com.flooferland.showbiz.utils.rl
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload

class ConnectionDataPacket(val id: OwnerId, val portId: String, val data: ByteArray?, val hash: Int) : CustomPacketPayload {
    override fun type() = type

    companion object {
        val type = CustomPacketPayload.Type<ConnectionDataPacket>(rl("cdata"))
        val codec = StreamCodec.of<FriendlyByteBuf, ConnectionDataPacket>(
            { buf, packet ->
                packet.id.encode(buf)
                buf.writeUtf(packet.portId, 16)
                buf.writeNullable(packet.data) { buf, array -> buf.writeByteArray(array) }
                buf.writeInt(packet.hash)
            },
            { buf ->
                val id = OwnerId.decode(buf)
                val portId = buf.readUtf(16)
                val data = buf.readNullable { buf -> buf.readByteArray() }
                val hash = buf.readInt()
                ConnectionDataPacket(id, portId, data, hash)
            }
        )!!
    }
}