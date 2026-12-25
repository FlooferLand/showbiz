package com.flooferland.showbiz.renderers.layers

import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.blaze3d.vertex.VertexConsumer
import net.minecraft.client.renderer.LightTexture
import net.minecraft.client.renderer.MultiBufferSource
import net.minecraft.client.renderer.RenderType
import net.minecraft.util.CommonColors
import net.minecraft.util.FastColor
import software.bernie.geckolib.animatable.GeoAnimatable
import software.bernie.geckolib.cache.`object`.BakedGeoModel
import software.bernie.geckolib.renderer.GeoRenderer
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer

/** Quite a mouthful */
class BetterAutoGlowingGeoLayer<T>(renderer: GeoRenderer<T>) : AutoGlowingGeoLayer<T>(renderer) where T: GeoAnimatable {
    var shouldRender = false
    var colorTint = CommonColors.WHITE

    override fun getRenderType(animatable: T, bufferSource: MultiBufferSource?): RenderType? {
        if (!shouldRender) return null
        return super.getRenderType(animatable, bufferSource)
    }

    override fun render(poseStack: PoseStack, animatable: T, bakedModel: BakedGeoModel, renderType: RenderType?, bufferSource: MultiBufferSource?, buffer: VertexConsumer?, partialTick: Float, packedLight: Int, packedOverlay: Int) {
        if (!shouldRender) return

        val renderType = getRenderType(animatable, bufferSource)
        if (renderType != null) {
            val buffer = bufferSource?.getBuffer(renderType) ?: return
            val renderColor = getRenderer().getRenderColor(animatable, partialTick, packedLight).argbInt()
            val color = FastColor.ARGB32.multiply(renderColor, colorTint)
            getRenderer().reRender(
                bakedModel, poseStack, bufferSource, animatable, renderType,
                buffer, partialTick, LightTexture.FULL_SKY, packedOverlay,
                color
            )
        }
    }
}