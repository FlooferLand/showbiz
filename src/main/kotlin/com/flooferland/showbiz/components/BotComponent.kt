package com.flooferland.showbiz.components

import com.flooferland.showbiz.types.IBot
import com.flooferland.showbiz.types.ResourceId
import com.mojang.datafixers.util.Either
import com.mojang.serialization.Codec
import com.mojang.serialization.codecs.RecordCodecBuilder
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec

data class BotComponent(var id: ResourceId, var variant: String = IBot.DEFAULT_VARIANT) {
    companion object {
        private val NEW_CODEC: Codec<BotComponent> = RecordCodecBuilder.create { instance ->
            instance.group(
                ResourceId.CODEC.fieldOf("id").forGetter { it.id },
                Codec.STRING.fieldOf("variant").forGetter { it.variant }
            ).apply(instance, ::BotComponent)
        }

        val CODEC: Codec<BotComponent> =
            Codec.either(ResourceId.CODEC, NEW_CODEC).xmap(
                { either -> either.map(
                    { oldId -> BotComponent(oldId) },
                    { component -> component }
                ) },
                { component -> Either.right(component) }
            )

        val STREAM_CODEC: StreamCodec<RegistryFriendlyByteBuf, BotComponent> = StreamCodec.of(
            { buf, opt ->
                ResourceId.STREAM_CODEC.encode(buf, opt.id)
                ByteBufCodecs.STRING_UTF8.encode(buf, opt.variant)
            },
            { buf -> BotComponent(
                id = ResourceId.STREAM_CODEC.decode(buf),
                variant = ByteBufCodecs.STRING_UTF8.decode(buf)
            ) }
        )
    }
}