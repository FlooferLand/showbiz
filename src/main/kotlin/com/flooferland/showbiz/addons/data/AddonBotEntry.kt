package com.flooferland.showbiz.addons.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.codec.ByteBufCodecs

@Serializable
data class AddonBotEntry(
    val name: String,
    val authors: List<String>,
    val description: String = "",
    val accepts: FormatHint = FormatHint(),

    @SerialName("old_scale")
    val oldScale: Boolean = false
) {
    fun encode(buf: FriendlyByteBuf) {
        buf.writeUtf(name)
        buf.writeCollection(authors, ByteBufCodecs.STRING_UTF8)
        buf.writeUtf(description)
        buf.writeBoolean(oldScale)
        accepts.encode(buf)
    }
    companion object {
        fun decode(buf: FriendlyByteBuf) = AddonBotEntry(
            name = buf.readUtf(),
            authors = buf.readCollection({ ArrayList(it) }, ByteBufCodecs.STRING_UTF8),
            description = buf.readUtf(),
            oldScale = buf.readBoolean(),
            accepts = FormatHint.decode(buf)
        )
    }
}

// Temporary / old field
@Serializable
data class FormatHint(
    val rockafire: Boolean = false,
    val fnaf1: Boolean = false,
    val other: Boolean = false
) {
    fun encode(buf: FriendlyByteBuf) {
        buf.writeBoolean(rockafire)
        buf.writeBoolean(fnaf1)
        buf.writeBoolean(other)
    }
    companion object {
        fun decode(buf: FriendlyByteBuf) = FormatHint(
            rockafire = buf.readBoolean(),
            fnaf1 = buf.readBoolean(),
            other = buf.readBoolean()
        )
    }
}
