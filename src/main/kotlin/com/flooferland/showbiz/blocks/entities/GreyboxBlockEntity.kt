package com.flooferland.showbiz.blocks.entities

import com.flooferland.showbiz.registry.ModBlocks
import com.flooferland.showbiz.types.connection.ConnectionManager
import com.flooferland.showbiz.types.connection.IConnectable
import com.flooferland.showbiz.types.connection.PortDirection
import com.flooferland.showbiz.types.connection.data.PackedAudioData
import com.flooferland.showbiz.types.connection.data.PackedShowData
import com.flooferland.showbiz.types.connection.data.PackedVideoData
import com.flooferland.showbiz.types.updateindicator.DevUpdateIndicator
import com.flooferland.showbiz.types.updateindicator.IDevUpdateIndicator
import net.minecraft.core.BlockPos
import net.minecraft.core.HolderLookup
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.state.BlockState

class GreyboxBlockEntity(pos: BlockPos, state: BlockState) : BlockEntity(ModBlocks.Greybox.entityType!!, pos, state), IConnectable, IDevUpdateIndicator {
    override val connectionManager = ConnectionManager(this)
    val show = connectionManager.port("show", PackedShowData(), PortDirection.Both, autoUseReceived = false) {
        send(it)
    }
    val audio = connectionManager.port("audio", PackedAudioData(), PortDirection.Both) {
        send(it)
    }
    val video = connectionManager.port("video", PackedVideoData(), PortDirection.Both) {
        send(it)
    }

    override val devUpdateIndicator = DevUpdateIndicator(this) {
        pos(0.75, 0.25, 0.7)
    }

    override fun saveAdditional(tag: CompoundTag, registries: HolderLookup.Provider) {
        devUpdateIndicator.saveAdditional()
        connectionManager.save(tag)
    }

    override fun loadAdditional(tag: CompoundTag, registries: HolderLookup.Provider) {
        devUpdateIndicator.loadAdditional()
        connectionManager.load(tag)
    }

    override fun getUpdateTag(registries: HolderLookup.Provider): CompoundTag? {
        val tag = super.getUpdateTag(registries)
        saveAdditional(tag, registries)
        return tag
    }

    override fun getUpdatePacket(): ClientboundBlockEntityDataPacket =
        ClientboundBlockEntityDataPacket.create(this)
}