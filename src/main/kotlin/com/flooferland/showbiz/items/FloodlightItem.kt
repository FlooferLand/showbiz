package com.flooferland.showbiz.items

import com.flooferland.showbiz.Permissions.Companion.mayPlaceAt
import com.flooferland.showbiz.entities.FloodlightEntity
import com.flooferland.showbiz.items.base.FancyItem
import com.flooferland.showbiz.registry.ModComponents
import com.flooferland.showbiz.types.stackplace.IStackPlacement
import com.flooferland.showbiz.utils.roundDegrees
import net.minecraft.core.Direction
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.Entity
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.context.UseOnContext
import net.minecraft.world.level.Level

class FloodlightItem(id: ResourceLocation, properties: Properties) : FancyItem(id, properties), IStackPlacement {
    override val placementSettings = IStackPlacement.PlacementSettings(
        canHangDown = true,
        faceAway = true
    )

    override fun useOn(ctx: UseOnContext): InteractionResult {
        val level = ctx.level as? ServerLevel ?: return InteractionResult.SUCCESS
        val player = ctx.player ?: return InteractionResult.PASS
        val pos = ctx.clickedPos
        val stack = ctx.itemInHand
        if (!player.mayPlaceAt(level, pos, stack)) return InteractionResult.FAIL

        val canPlaceOnBlock = (ctx.clickedFace == Direction.DOWN || ctx.clickedFace == Direction.UP)
        if (ctx.hand == InteractionHand.MAIN_HAND && canPlaceOnBlock) {
            val floodlight = stack.get(ModComponents.Floodlight.type) ?: return InteractionResult.PASS
            floodlight.turn.x = roundDegrees(ctx.rotation)

            if (canPlaceAt(ctx)) {
                val entity = FloodlightEntity(level, floodlight)
                placeEntity(entity, ctx)
                entity.turn.x = roundDegrees(entity.yRot)
                entity.supportBlock = pos
                entity.supportBlockLoc = entity.position()
                entity.updateYaw(entity.turn.x)
                entity.updateState()
                entity.supportBlockLoc?.let { entity.setFloodPos(it.x, it.y, it.z) }
                level.addFreshEntity(entity)
                player.setItemInHand(ctx.hand, ItemStack.EMPTY)
            }
        }
        return InteractionResult.PASS
    }

    override fun getEntity(level: Level, stack: ItemStack): Entity? {
        val floodlight = stack.get(ModComponents.Floodlight.type) ?: return null
        return FloodlightEntity(level, floodlight)
    }
}