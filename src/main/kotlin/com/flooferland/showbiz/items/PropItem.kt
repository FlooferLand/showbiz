package com.flooferland.showbiz.items

import com.flooferland.showbiz.Permissions.Companion.mayPlaceAt
import com.flooferland.showbiz.components.PropComponent
import com.flooferland.showbiz.entities.PropEntity
import com.flooferland.showbiz.items.base.FancyItem
import com.flooferland.showbiz.registry.ModComponents
import com.flooferland.showbiz.types.stackplace.IStackPlacement
import com.flooferland.showbiz.utils.Extensions.applyComponent
import com.flooferland.showbiz.utils.rl
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.InteractionResult
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.context.UseOnContext
import net.minecraft.world.level.Level
import org.apache.commons.lang3.mutable.MutableObject
import software.bernie.geckolib.animatable.GeoItem
import software.bernie.geckolib.animatable.SingletonGeoAnimatable
import software.bernie.geckolib.animatable.client.GeoRenderProvider
import software.bernie.geckolib.animation.AnimatableManager
import software.bernie.geckolib.util.GeckoLibUtil
import java.util.function.Consumer

class PropItem(id: ResourceLocation, properties: Properties) : FancyItem(id, properties), GeoItem, IStackPlacement {
    val renderProviderHolder = MutableObject<GeoRenderProvider>()
    val cache = GeckoLibUtil.createInstanceCache(this)!!
    override fun getAnimatableInstanceCache() = cache
    override fun createGeoRenderer(consumer: Consumer<GeoRenderProvider>) = consumer.accept(renderProviderHolder.value)
    init {
        SingletonGeoAnimatable.registerSyncedAnimatable(this)
    }
    override fun registerControllers(controllers: AnimatableManager.ControllerRegistrar) = Unit

    override fun getName(stack: ItemStack): Component {
        val id = stack.get(ModComponents.Prop.type)?.id ?: return super.getName(stack)
        return Component.translatable("item.${id.namespace}.prop.${id.path}");
    }

    override fun getEntity(level: Level, stack: ItemStack) = PropEntity(level, stack)

    override fun useOn(ctx: UseOnContext): InteractionResult {
        val level = ctx.level ?: return InteractionResult.SUCCESS
        val player = ctx.player ?: return InteractionResult.PASS
        if (level.isClientSide) return InteractionResult.SUCCESS

        val pos = ctx.clickedPos.above()
        val stack = ctx.itemInHand
        if (!player.mayPlaceAt(level, pos, stack)) return InteractionResult.FAIL

        if (canPlaceAt(ctx)) {
            val entity = PropEntity(level, stack)
            placeEntity(entity, ctx)
            entity.playPlaceSound(player)
            level.addFreshEntity(entity)
            stack.shrink(1)
        }
        return InteractionResult.SUCCESS
    }

    override fun getDefaultInstance() =
        ItemStack(this).also { it.applyComponent(ModComponents.Prop.type, PropComponent(rl("moonshine"))) }
}