package com.flooferland.showbiz.network.packets

import com.flooferland.showbiz.types.OwnerId
import com.flooferland.showbiz.utils.rl
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import java.util.*

class ModelPartInteractPacket(val name: String, val ownerId: OwnerId, val player: UUID) : CustomPacketPayload {
    override fun type() = type

    companion object {
        val type = CustomPacketPayload.Type<ModelPartInteractPacket>(rl("modelpart_interact"))
        val codec = StreamCodec.of<FriendlyByteBuf, ModelPartInteractPacket>(
            { buf, packet ->
                packet.ownerId.encode(buf)
                buf.writeUtf(packet.name)
                buf.writeUUID(packet.player)
            },
            { buf ->
                val ownerId = OwnerId.decode(buf)
                val name = buf.readUtf()
                val player = buf.readUUID()
                ModelPartInteractPacket(
                    name = name,
                    ownerId = ownerId,
                    player = player
                )
            }
        )!!
    }
}