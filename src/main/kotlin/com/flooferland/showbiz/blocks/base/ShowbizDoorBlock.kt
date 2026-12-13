package com.flooferland.showbiz.blocks.base

import com.flooferland.showbiz.registry.ModSetTypes
import net.minecraft.core.BlockPos
import net.minecraft.server.level.ServerLevel
import net.minecraft.sounds.SoundSource
import net.minecraft.util.RandomSource
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.ai.targeting.TargetingConditions
import net.minecraft.world.entity.player.Player
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.DoorBlock
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.gameevent.GameEvent
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.BlockHitResult

class ShowbizDoorBlock(properties: Properties) : DoorBlock(ModSetTypes.ShowbizWood.type, properties.noOcclusion()) {
    override fun useWithoutItem(state: BlockState, level: Level, pos: BlockPos, player: Player, hitResult: BlockHitResult): InteractionResult? {
        val bounds = AABB.ofSize(pos.center, 5.0, 3.0, 5.0)
        val nearestPlayer = getNearestPlayer(level, pos, bounds)

        // Ignoring far players to fix a bug with the door closing the same tick
        if (!state.getValue(OPEN) && nearestPlayer == null) {
            return InteractionResult.sidedSuccess(level.isClientSide)
        } else if (state.getValue(OPEN) && nearestPlayer != null) {
            return InteractionResult.sidedSuccess(level.isClientSide)
        }

        // Interacting
        setOpenButBetter(state, level, pos, player, state.getValue(OPEN).not())
        level.scheduleTick(pos, this, 1)
        return InteractionResult.sidedSuccess(level.isClientSide)
    }

    override fun neighborChanged(state: BlockState, level: Level, pos: BlockPos, neighborBlock: Block, neighborPos: BlockPos, movedByPiston: Boolean) {
        super.neighborChanged(state, level, pos, neighborBlock, neighborPos, movedByPiston)
        level.scheduleTick(pos, this, 1)
    }

    fun getNearestPlayer(level: Level, blockPos: BlockPos, bounds: AABB): Player? {
        return level.getNearestEntity(
            Player::class.java,
            TargetingConditions.forNonCombat(),
            null,
            blockPos.center.x, blockPos.center.y, blockPos.center.z,
            bounds
        )
    }

    override fun tick(state: BlockState, level: ServerLevel, blockPos: BlockPos, random: RandomSource) {
        val forward = state.getValue(FACING).opposite
        val center = blockPos.center.relative(forward, 0.5)
        val other1 = forward.clockWise.step().mul(0.3f)
        val other2 = forward.counterClockWise.step().mul(0.3f)
        val bounds = AABB.ofSize(center, 0.6, 2.0, 0.6)
        val entity = getNearestPlayer(
            level, blockPos,
            bounds
                .expandTowards(other1.x.toDouble(), other1.y.toDouble(), other1.z.toDouble())
                .expandTowards(other2.x.toDouble(), other2.y.toDouble(), other2.z.toDouble())
        )

        val open = state.getValue(OPEN)
        if (entity == null && open) {
            val backward = forward.opposite.step().mul(2.0f)
            val forward = forward.step().mul(2.0f)
            val entity = getNearestPlayer(
                level, blockPos,
                bounds
                    .expandTowards(forward.x.toDouble(), forward.y.toDouble(), forward.z.toDouble())
                    .expandTowards(backward.x.toDouble(), backward.y.toDouble(), backward.z.toDouble())
            )
            if (entity == null) setOpenButBetter(state, level, blockPos, entity, false)
        } else if (entity != null && !open) {
            setOpenButBetter(state, level, blockPos, entity, true)
        }
        level.scheduleTick(blockPos, this, 1)
    }

    fun setOpenButBetter(state: BlockState, level: Level, pos: BlockPos, entity: Entity?, open: Boolean): Boolean {
        var state = state
        state = state.setValue(OPEN, open)
        level.setBlockAndUpdate(pos, state)
        level.gameEvent(entity, if (open) GameEvent.BLOCK_OPEN else GameEvent.BLOCK_CLOSE, pos)
        playDoorSound(entity, level, pos, open)
        return true
    }
    fun playDoorSound(entity: Entity?, level: Level, pos: BlockPos, isOpening: Boolean) {
        val crouching = entity?.isCrouching ?: false
        level.playSound(
            null,
            pos,
            if (isOpening) type().doorOpen() else type().doorClose(),
            SoundSource.BLOCKS,
            if (crouching) 0.3f else 1.0f,
            level.getRandom().nextFloat() * 0.1f + 0.9f
        )
    }
}
