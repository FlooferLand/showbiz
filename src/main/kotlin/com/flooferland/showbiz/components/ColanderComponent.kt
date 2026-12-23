package com.flooferland.showbiz.components

import com.mojang.serialization.Codec
import com.mojang.serialization.codecs.RecordCodecBuilder
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec
import net.minecraft.util.CommonColors
import net.minecraft.world.item.ItemStack
import java.util.*
import kotlin.jvm.optionals.getOrNull

data class ColanderComponent(
    var north: ItemStack? = null,
    var east: ItemStack? = null,
    var south: ItemStack? = null,
    var west: ItemStack? = null,
    var color: Int = CommonColors.WHITE
) {
    companion object {
        val CODEC: Codec<ColanderComponent> = RecordCodecBuilder.create { instance ->
            instance.group(
                ItemStack.CODEC.optionalFieldOf("north").forGetter { Optional.ofNullable(it.north) },
                ItemStack.CODEC.optionalFieldOf("east").forGetter { Optional.ofNullable(it.east) },
                ItemStack.CODEC.optionalFieldOf("south").forGetter { Optional.ofNullable(it.south) },
                ItemStack.CODEC.optionalFieldOf("west").forGetter { Optional.ofNullable(it.west) },
                Codec.INT.fieldOf("color").forGetter { it.color },
            ).apply(instance) { north, east, south, west, color ->
                ColanderComponent(
                    north = north.getOrNull(),
                    east = east.getOrNull(),
                    south = south.getOrNull(),
                    west = west.getOrNull(),
                    color = color
                )
            }
        }

        val STREAM_CODEC: StreamCodec<RegistryFriendlyByteBuf, ColanderComponent> =
            ByteBufCodecs.fromCodecWithRegistries(CODEC)
    }
}