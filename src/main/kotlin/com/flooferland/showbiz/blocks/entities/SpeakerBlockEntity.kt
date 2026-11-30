package com.flooferland.showbiz.blocks.entities

import com.flooferland.showbiz.registry.ModBlocks
import com.flooferland.showbiz.types.AudioChannel
import com.flooferland.showbiz.types.OwnerId
import com.flooferland.showbiz.types.connection.ConnectionManager
import com.flooferland.showbiz.types.connection.IConnectable
import com.flooferland.showbiz.types.connection.PortDirection
import com.flooferland.showbiz.types.connection.data.PackedAudioData
import com.flooferland.showbiz.types.updateindicator.DevUpdateIndicator
import com.flooferland.showbiz.types.updateindicator.IDevUpdateIndicator
import com.flooferland.showbiz.utils.Extensions.getStringOrNull
import net.minecraft.core.BlockPos
import net.minecraft.core.HolderLookup
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.state.BlockState

class SpeakerBlockEntity(pos: BlockPos, blockState: BlockState) : BlockEntity(ModBlocks.Speaker.entityType!!, pos, blockState), IConnectable, IDevUpdateIndicator {
    override val connectionManager = ConnectionManager(this)
    val audio = connectionManager.port("audio", PackedAudioData(), PortDirection.In) {
        val level = level as? ServerLevel ?: return@port
        it.withChannel(channel).tick(level, OwnerId.ofEntity(this@SpeakerBlockEntity))
    }

    override val devUpdateIndicator = DevUpdateIndicator(this) {
        pos(0.75, 0.25, 1.0)
    }

    var channel = AudioChannel.DEFAULT

    override fun saveAdditional(tag: CompoundTag, registries: HolderLookup.Provider) {
        devUpdateIndicator.saveAdditional()
        connectionManager.save(tag)
        tag.putString("channel", channel.id)
    }

    override fun loadAdditional(tag: CompoundTag, registries: HolderLookup.Provider) {
        devUpdateIndicator.loadAdditional()
        connectionManager.load(tag)
        channel = tag.getStringOrNull("channel")?.let { AudioChannel.from(it) } ?: AudioChannel.DEFAULT
    }

    override fun getUpdateTag(registries: HolderLookup.Provider): CompoundTag? {
        val tag = super.getUpdateTag(registries)
        saveAdditional(tag, registries)
        return tag
    }

    override fun getUpdatePacket(): ClientboundBlockEntityDataPacket =
        ClientboundBlockEntityDataPacket.create(this)
}