package com.flooferland.showbiz.blocks.entities

import com.flooferland.showbiz.registry.ModBlocks
import com.flooferland.showbiz.types.connection.ConnectionManager
import com.flooferland.showbiz.types.connection.IConnectable
import com.flooferland.showbiz.types.connection.PortDirection
import com.flooferland.showbiz.types.connection.data.PackedShowData
import com.flooferland.showbiz.types.entity.PlayerProgrammingData
import com.flooferland.showbiz.utils.Extensions.getUUIDArray
import com.flooferland.showbiz.utils.Extensions.putUUIDArray
import net.minecraft.core.BlockPos
import net.minecraft.core.HolderLookup
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.chat.Component
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket
import net.minecraft.world.entity.player.Player
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.state.BlockState
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.roundToInt
import kotlin.math.sqrt

class ProgrammerBlockEntity(pos: BlockPos, blockState: BlockState) : BlockEntity(ModBlocks.Programmer.entityType!!, pos, blockState), IConnectable {
    override val connectionManager = ConnectionManager(this)
    val show = connectionManager.port("show", PackedShowData(), PortDirection.Both)

    val operators = CopyOnWriteArrayList<Player>()

    fun tick(level: Level, pos: BlockPos, state: BlockState) {
        // Cleaning up operators
        operators.removeIf {
            val distSqr = it.distanceToSqr(pos.center)
            val shouldRemove = it.isRemoved || distSqr > playerMaxDistSqr
            if (shouldRemove) {
                val data = PlayerProgrammingData.getFromPlayer(it)
                data.cleanBasic()
                data.saveToPlayer(it)
                it.displayClientMessage(Component.literal("Exited programming mode"), true)
            } else if (distSqr > (playerMaxDistSqr / 2)) {
                it.displayClientMessage(Component.literal("Too far from the programmer! (${sqrt(distSqr).roundToInt() - sqrt(playerMaxDistSqr / 2).toInt() + 1} blocks too far)"), true)
            }
            shouldRemove
        }

        // Show recording
        if (operators.isEmpty()) return
        show.data.signal.reset()
        show.data.playing = true
        for (player in operators) {
            val data = PlayerProgrammingData.getFromPlayer(player)
            for ((i, heldKey) in data.heldKeys.withIndex()) {
                if (!heldKey) continue
                val mappedBits = data.mapKeyToBit(i) ?: continue
                val (mapping, bits) = mappedBits.getFirstNotEmpty() ?: continue
                if (show.data.mapping != null && show.data.mapping != mapping && bits.any { bit -> show.data.signal.frameHas(bit) }) {
                    player.displayClientMessage(Component.literal("Conflicting mappings: last=${show.data.mapping}, now=$mapping"), true)
                }
                show.data.mapping = mapping
                show.data.signal += bits
            }
        }
        show.send()
    }

    // TODO: Operators don't show for other players..

    override fun saveAdditional(tag: CompoundTag, registries: HolderLookup.Provider) {
        connectionManager.save(tag)
        tag.putUUIDArray("operators", operators.map { it.uuid })
    }

    override fun loadAdditional(tag: CompoundTag, registries: HolderLookup.Provider) {
        connectionManager.load(tag)
        tag.getUUIDArray("operators")?.let { ids ->
            operators.clear()
            ids.forEach { id -> (level?.getPlayerByUUID(id))?.let { operators.add(it) } }
        }
    }

    override fun getUpdateTag(registries: HolderLookup.Provider): CompoundTag? {
        val tag = super.getUpdateTag(registries)
        saveAdditional(tag, registries)
        return tag
    }

    override fun getUpdatePacket(): ClientboundBlockEntityDataPacket =
        ClientboundBlockEntityDataPacket.create(this)

    companion object {
        val playerMaxDistSqr = 16.0f.let { it * it }
    }
}