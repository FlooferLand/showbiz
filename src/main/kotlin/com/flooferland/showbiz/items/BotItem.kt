package com.flooferland.showbiz.items

import com.flooferland.showbiz.Permissions.Companion.mayPlaceAt
import com.flooferland.showbiz.Showbiz
import com.flooferland.showbiz.Showbiz.MOD_ID
import com.flooferland.showbiz.components.BotComponent
import com.flooferland.showbiz.entities.BotEntity
import com.flooferland.showbiz.items.base.FancyItem
import com.flooferland.showbiz.registry.ModComponents
import com.flooferland.showbiz.types.ResourceId
import com.flooferland.showbiz.types.stackplace.IStackPlacement
import net.minecraft.ChatFormatting
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.Entity
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.context.UseOnContext
import net.minecraft.world.level.Level

class BotItem(id: ResourceLocation, properties: Properties) : FancyItem(id, properties), IStackPlacement {
    override fun getEntity(level: Level, stack: ItemStack): Entity? {
        val botComp = stack.getOrDefault(
            ModComponents.Bot.type,
            BotComponent(id = firstBotIdOrDefault())
        )
        return BotEntity(level, botComp)
    }

    override fun useOn(ctx: UseOnContext): InteractionResult {
        val level = ctx.level ?: return InteractionResult.SUCCESS
        val player = ctx.player ?: return InteractionResult.PASS
        val pos = ctx.clickedPos
        val stack = ctx.itemInHand
        if (!player.mayPlaceAt(level, pos, stack)) return InteractionResult.FAIL

        if (canPlaceAt(ctx) && ctx.hand == InteractionHand.MAIN_HAND) {
            val botComp = stack.get(ModComponents.Bot.type) ?: BotComponent(firstBotIdOrDefault())
            if (level is ServerLevel) {
                val entity = BotEntity(level, botComp)
                placeEntity(entity, ctx)
                level.addFreshEntity(entity)
            }
            player.setItemInHand(ctx.hand, ItemStack.EMPTY)
        }
        return InteractionResult.SUCCESS
    }

    override fun getDefaultInstance(): ItemStack =
        ItemStack(this).also { it.set(ModComponents.Bot.type, BotComponent(firstBotIdOrDefault())) }

    override fun getName(stack: ItemStack): Component {
        val comp = Component.empty().append(super.getName(stack))
        stack.get(ModComponents.Bot.type)?.let { botComp ->
            comp.append(Component.literal(" (${botComp.id})").withStyle(ChatFormatting.GRAY))
        }
        return comp
    }

    companion object {
        // Two defaults since defaultBotId should probably be nullable
        fun firstBotIdOrDefault(): ResourceId =
            firstBotIdOrNull() ?: ResourceId("showbiz", "beach_bear")
        fun firstBotIdOrNull(): ResourceId? =
            Showbiz.bots.keys
                .sortedWith(compareBy({ it.namespace != MOD_ID }, { it.toString() }))
                .firstOrNull()
    }
}