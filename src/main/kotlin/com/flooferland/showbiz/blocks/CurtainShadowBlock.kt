package com.flooferland.showbiz.blocks

import com.flooferland.showbiz.Permissions.Companion.mayInteractWith
import com.flooferland.showbiz.blocks.entities.CurtainBlockEntity
import com.flooferland.showbiz.items.WandItem
import com.flooferland.showbiz.registry.ModBlocks
import com.flooferland.showbiz.utils.Extensions.applyChange
import net.minecraft.core.BlockPos
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.ItemInteractionResult
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.BlockGetter
import net.minecraft.world.level.Level
import net.minecraft.world.level.LevelAccessor
import net.minecraft.world.level.LevelReader
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.LevelEvent
import net.minecraft.world.level.block.RenderShape
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.shapes.BooleanOp
import net.minecraft.world.phys.shapes.CollisionContext
import net.minecraft.world.phys.shapes.Shapes
import net.minecraft.world.phys.shapes.VoxelShape

class CurtainShadowBlock(props: Properties) : Block(props) {
    override fun getRenderShape(state: BlockState): RenderShape = RenderShape.INVISIBLE

    fun getParent(level: BlockGetter, pos: BlockPos): BlockPos? {
        var found: BlockPos? = null
        for (y in 0..CurtainBlockEntity.MAX_LENGTH) {
            val pos = pos.above(y)
            if (level.getBlockEntity(pos) as? CurtainBlockEntity != null) {
                found = pos
                break
            }
        }
        return found
    }

    override fun neighborChanged(state: BlockState, level: Level, pos: BlockPos, neighborBlock: Block, neighborPos: BlockPos, movedByPiston: Boolean) {
        super.neighborChanged(state, level, pos, neighborBlock, neighborPos, movedByPiston)
        if (getParent(level, pos) == null)
            level.removeBlock(pos, false)
    }

    override fun getShape(state: BlockState, level: BlockGetter, pos: BlockPos, context: CollisionContext): VoxelShape? {
        val entity = getParent(level, pos)?.let { level.getBlockEntity(it) as? CurtainBlockEntity }
        return Shapes.join(entity?.getRenderShape() ?: Shapes.block(), Shapes.block(), BooleanOp.AND)
    }

    override fun getCollisionShape(state: BlockState, level: BlockGetter, pos: BlockPos, context: CollisionContext) =
        Shapes.empty()!!

    override fun useItemOn(stack: ItemStack, state: BlockState, level: Level, pos: BlockPos, player: Player, hand: InteractionHand, hitResult: BlockHitResult): ItemInteractionResult {
        val parentPos = getParent(level, pos) ?: return ItemInteractionResult.FAIL
        val parentState = level.getBlockState(parentPos) ?: state
        return (ModBlocks.CurtainBlock.block as CurtainBlock).useItemOn(stack, parentState, level, parentPos, player, hand, hitResult)
    }

    override fun useWithoutItem(state: BlockState, level: Level, pos: BlockPos, player: Player, hitResult: BlockHitResult): InteractionResult {
        val parentPos = getParent(level, pos) ?: return InteractionResult.FAIL
        val parentEntity = level.getBlockEntity(parentPos) as? CurtainBlockEntity ?: return InteractionResult.FAIL

        if (!player.mayInteractWith(parentEntity)) return InteractionResult.FAIL
        if (player.isHolding { it.item is WandItem }) return InteractionResult.FAIL
        parentEntity.setCurtains(!parentEntity.isOpen)
        return InteractionResult.SUCCESS
    }

    override fun destroy(level: LevelAccessor, pos: BlockPos, state: BlockState) {
        // level.setBlock(pos, ModBlocks.CurtainBlockShadow.block.defaultBlockState(), 3)
        val blockEntity = getParent(level, pos)?.let { level.getBlockEntity(it) as? CurtainBlockEntity } ?: return
        blockEntity.applyChange(true) {
            blockEntity.openCurtains()
        }
    }

    override fun spawnDestroyParticles(level: Level, player: Player, pos: BlockPos, state: BlockState) {
        val parentPos = getParent(level, pos) ?: pos
        val data = BLOCK_STATE_REGISTRY.getId(ModBlocks.CurtainBlock.block.defaultBlockState())
        level.levelEvent(player, LevelEvent.PARTICLES_DESTROY_BLOCK, parentPos, data)
    }

    override fun getCloneItemStack(level: LevelReader, pos: BlockPos, state: BlockState) =
        ModBlocks.CurtainBlock.item.defaultInstance!!
}