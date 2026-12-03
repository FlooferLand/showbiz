package com.flooferland.showbiz.types

import com.flooferland.showbiz.utils.Extensions.voxelSnap
import dev.ryanhcode.sable.companion.SableCompanion
import net.minecraft.core.BlockPos
import net.minecraft.util.Mth
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.context.UseOnContext
import net.minecraft.world.level.Level
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.Vec3
import org.joml.Vector3f
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.round
import kotlin.math.sin

interface IStackPlacePreview {
    fun getEntity(level: Level, stack: ItemStack): Entity?

    fun canPlaceAt(level: Level, result: BlockHitResult): Boolean {
        return canPlaceAt(level, result.blockPos)
    }
    fun canPlaceAt(ctx: UseOnContext): Boolean {
        return canPlaceAt(ctx.level, ctx.clickedPos)
    }
    private fun canPlaceAt(level: Level, pos: BlockPos): Boolean {
        val placeState = level.getBlockState(pos)
        return !placeState.isAir
    }

    fun placeEntity(entity: Entity, ctx: UseOnContext) {
        placeEntity(entity, ctx.player ?: return, ctx.clickedPos, ctx.clickLocation)
    }
    fun placeEntity(entity: Entity, player: Player, ctx: BlockHitResult) {
        placeEntity(entity, player, ctx.blockPos, ctx.location)
    }
    private fun placeEntity(entity: Entity, player: Player, blockPos: BlockPos, pos: Vec3) {
        var pos = pos.voxelSnap()

        val state = entity.level().getBlockState(blockPos)
        if (state.canBeReplaced() && !state.canOcclude()) {
            pos = Vec3(pos.x, blockPos.bottomCenter.y, pos.z)
        }

        var worldYaw = player.yRot + 180f
        if (player.isCrouching) {
            pos = pos.voxelSnap(4.0)
            worldYaw = round(worldYaw / 45f) * 45f
        } else {
            worldYaw = round(worldYaw / 15f) * 15f
        }

        val subLevel = SableCompanion.INSTANCE.getContaining(
            player.level(),
            BlockPos.containing(pos)
        )

        val forward = Vector3f(-sin(worldYaw * Mth.DEG_TO_RAD), 0f, cos(worldYaw * Mth.DEG_TO_RAD))
        subLevel?.logicalPose()?.orientation()?.transformInverse(forward)

        val yaw = atan2(-forward.x.toDouble(), forward.z.toDouble()).toFloat() * Mth.RAD_TO_DEG

        entity.setPos(pos)
        entity.xRot = 0f
        entity.yRot = yaw
        entity.yRotO = yaw
        entity.yHeadRot = yaw
        if (entity is LivingEntity) {
            entity.yHeadRotO = yaw
            entity.yBodyRot = yaw
            entity.yBodyRotO = yaw
        }
    }
}