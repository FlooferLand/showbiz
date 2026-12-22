package com.flooferland.showbiz.renderers.base

import net.minecraft.resources.ResourceLocation
import software.bernie.geckolib.animatable.GeoAnimatable
import software.bernie.geckolib.model.DefaultedGeoModel

open class DefaultedArmorGeoModel<T: GeoAnimatable>(path: ResourceLocation) : DefaultedGeoModel<T>(path) {
    override fun subtype() = "armor"
}