package com.flooferland.showbiz.blocks

import com.flooferland.showbiz.ServerPackets
import com.flooferland.showbiz.blocks.base.FacingEntityBlock
import com.flooferland.showbiz.blocks.entities.SpotlightBlockEntity
import com.flooferland.showbiz.network.packets.editscreen.SpotlightEditPacket
import com.flooferland.showbiz.registry.ModBlocks
import com.flooferland.showbiz.types.OwnerId
import com.flooferland.showbiz.utils.Extensions.applyChange
import com.flooferland.showbiz.utils.Extensions.handleEditScreen
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.world.InteractionHand
import net.minecraft.world.ItemInteractionResult
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.context.BlockPlaceContext
import net.minecraft.world.level.BlockGetter
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.RenderShape
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.entity.BlockEntityTicker
import net.minecraft.world.level.block.entity.BlockEntityType
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.redstone.Redstone
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.shapes.CollisionContext
import net.minecraft.world.phys.shapes.Shapes
import net.minecraft.world.phys.shapes.VoxelShape
import kotlin.jvm.optionals.getOrNull

class SpotlightBlock(props: Properties) : FacingEntityBlock(props) {
    override val codec = simpleCodec(::SpotlightBlock)!!
    override fun getRenderShape(state: BlockState): RenderShape = RenderShape.INVISIBLE
    override fun newBlockEntity(pos: BlockPos, state: BlockState) =
        ModBlocks.Spotlight.entityType!!.create(pos, state)!!

    override fun hasDynamicShape() = true
    override fun getShape(state: BlockState, level: BlockGetter, pos: BlockPos, context: CollisionContext): VoxelShape? {
        var shape = when (state.getOptionalValue(FACING).getOrNull()) {
            Direction.NORTH -> Shapes.box(0.359375, 0.484375, 0.4375, 0.640625, 1.09375, 0.75)
            Direction.SOUTH -> Shapes.box(0.359375, 0.484375, 0.25, 0.640625, 1.09375, 0.5625)
            Direction.WEST -> Shapes.box(0.46875, 0.484375, 0.328125, 0.75, 1.09375, 0.640625)
            Direction.EAST -> Shapes.box(0.25, 0.484375, 0.34375, 0.53125, 1.09375, 0.65625)
            else -> super.getShape(state, level, pos, context)
        }
        (level.getBlockEntity(pos) as? SpotlightBlockEntity)?.let { entity ->
            if (entity.supportBelow && !entity.supportAbove)
                shape = shape.move(0.0, -0.5, 0.0)
        }
        return shape
    }

    override fun getStateForPlacement(context: BlockPlaceContext): BlockState {
        return super.getStateForPlacement(context)
            .setValue(FACING, context.horizontalDirection)
    }

    override fun <T : BlockEntity?> getTicker(level: Level, state: BlockState, type: BlockEntityType<T>) =
        BlockEntityTicker<T> { level, pos, blockState, entity -> (entity as? SpotlightBlockEntity)?.tick(level, pos, blockState) }

    override fun useItemOn(stack: ItemStack, state: BlockState, level: Level, pos: BlockPos, player: Player, hand: InteractionHand, hitResult: BlockHitResult): ItemInteractionResult? {
        return handleEditScreen(stack, state, level, pos, player, hand, hitResult)
    }

    override fun onPlace(state: BlockState, level: Level, pos: BlockPos, oldState: BlockState, movedByPiston: Boolean) {
        super.onPlace(state, level, pos, oldState, movedByPiston)
        if (level.isClientSide) return
        updateState(level, pos)
    }

    override fun neighborChanged(state: BlockState, level: Level, pos: BlockPos, neighborBlock: Block, neighborPos: BlockPos, movedByPiston: Boolean) {
        super.neighborChanged(state, level, pos, neighborBlock, neighborPos, movedByPiston)
        if (level.isClientSide) return
        updateState(level, pos)
    }

    fun updateState(level: Level, pos: BlockPos) {
        val entity = level.getBlockEntity(pos) as? SpotlightBlockEntity ?: return
        val signal = (level.getSignal(pos.above(), Direction.UP) + level.getSignal(pos.below(), Direction.DOWN)).coerceIn(Redstone.SIGNAL_MIN, Redstone.SIGNAL_MAX)
        val supportAbove = Block.canSupportCenter(level, pos.above(), Direction.DOWN)
        val supportBelow = Block.canSupportCenter(level, pos.below(), Direction.UP)
        if (signal != entity.redstoneSignal || supportAbove != entity.supportAbove || supportBelow != entity.supportBelow) {
            entity.applyChange(true) {
                this.redstoneSignal = signal
                this.supportAbove = supportAbove
                this.supportBelow = supportBelow
            }
        }
    }

    companion object {
        init {
            ServerPackets.listen(SpotlightEditPacket.type) { packet, context ->
                val player = context.player() ?: return@listen
                val blockEntity = (packet.base.id as? OwnerId.BlockId)?.grabBlockEntity(player.serverLevel()) as? SpotlightBlockEntity ?: return@listen
                blockEntity.applyChange(true) {
                    blockEntity.applyPacket(packet)
                }
            }
        }
    }
}