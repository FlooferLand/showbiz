package com.flooferland.showbiz.renderers

import com.flooferland.showbiz.blocks.entities.SpotlightBlockEntity
import com.flooferland.showbiz.models.SpotlightModel
import com.flooferland.showbiz.renderers.base.GeoFixedBlockEntityRenderer
import com.flooferland.showbiz.renderers.layers.BetterAutoGlowingGeoLayer
import com.mojang.blaze3d.vertex.PoseStack
import net.minecraft.client.renderer.MultiBufferSource
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider
import net.minecraft.util.CommonColors

class SpotlightBlockEntityRenderer(val context: BlockEntityRendererProvider.Context) : GeoFixedBlockEntityRenderer<SpotlightBlockEntity>(SpotlightModel()) {
    val glow = BetterAutoGlowingGeoLayer(this)
    init { addRenderLayer(glow) }

    override fun render(entity: SpotlightBlockEntity, partialTick: Float, poseStack: PoseStack, bufferSource: MultiBufferSource, packedLight: Int, packedOverlay: Int) {
        glow.shouldRender = entity.isLit
        if (glow.shouldRender) {
            glow.colorTint = entity.light?.getAccurateColor()?.toSRGB()?.pack() ?: CommonColors.WHITE
        }
        super.render(entity, partialTick, poseStack, bufferSource, packedLight, packedOverlay)
    }
}