package com.flooferland.showbiz.items

import com.flooferland.showbiz.registry.ModComponents
import com.flooferland.showbiz.utils.Extensions.gray
import com.flooferland.showbiz.utils.Extensions.literal
import com.flooferland.showbiz.utils.Extensions.plus
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.util.CommonColors
import net.minecraft.world.item.ArmorItem
import net.minecraft.world.item.ArmorMaterials
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.TooltipFlag
import org.apache.commons.lang3.mutable.MutableObject
import software.bernie.geckolib.animatable.GeoItem
import software.bernie.geckolib.animatable.SingletonGeoAnimatable
import software.bernie.geckolib.animatable.client.GeoRenderProvider
import software.bernie.geckolib.animation.AnimatableManager
import software.bernie.geckolib.util.GeckoLibUtil
import java.util.function.Consumer

class ColanderItem(id: ResourceLocation, properties: Properties) : ArmorItem(ArmorMaterials.CHAIN, ArmorItem.Type.HELMET, properties), GeoItem {
    val renderProviderHolder = MutableObject<GeoRenderProvider>()
    val cache = GeckoLibUtil.createInstanceCache(this)!!
    override fun createGeoRenderer(consumer: Consumer<GeoRenderProvider>) = consumer.accept(renderProviderHolder.value)
    override fun getAnimatableInstanceCache() = cache
    override fun registerControllers(controllers: AnimatableManager.ControllerRegistrar) = Unit
    init {
        SingletonGeoAnimatable.registerSyncedAnimatable(this)
    }

    override fun appendHoverText(stack: ItemStack, context: TooltipContext, tooltip: MutableList<Component>, tooltipFlag: TooltipFlag) {
        super.appendHoverText(stack, context, tooltip, tooltipFlag)
        val comp = stack.get(ModComponents.Colander.type) ?: return

        val texts = mutableListOf<Component>()
        comp.north?.let { texts += "North: ".literal + it.hoverName }
        comp.east?.let { texts += "East: ".literal + it.hoverName }
        comp.south?.let { texts += "South: ".literal + it.hoverName }
        comp.west?.let { texts += "West: ".literal + it.hoverName }
        if (comp.color != CommonColors.WHITE) {
            texts += "Color: ".literal + "#${comp.color.toHexString(HexFormat.UpperCase).removePrefix("FF")}".literal.withColor(comp.color)
        }
        if (texts.isEmpty()) {
            texts += "No attachments".literal
            texts += "Add items from the crafting table".literal
        }
        tooltip += texts.map { it.copy().gray }
    }
}