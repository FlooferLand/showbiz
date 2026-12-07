package com.flooferland.showbiz.renderers

import com.flooferland.showbiz.blocks.entities.SpotlightBlockEntity
import com.flooferland.showbiz.models.SpotlightModel
import com.flooferland.showbiz.renderers.base.GeoFixedBlockEntityRenderer
import com.flooferland.showbiz.renderers.layers.BetterAutoGlowingGeoLayer
import com.mojang.blaze3d.vertex.PoseStack
import net.minecraft.client.renderer.MultiBufferSource
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider

class SpotlightBlockEntityRenderer(val context: BlockEntityRendererProvider.Context) : GeoFixedBlockEntityRenderer<SpotlightBlockEntity>(SpotlightModel()) {
    val glow = BetterAutoGlowingGeoLayer(this)
    init { addRenderLayer(glow) }

    override fun render(blockEntity: SpotlightBlockEntity, partialTick: Float, poseStack: PoseStack, bufferSource: MultiBufferSource, packedLight: Int, packedOverlay: Int) {
        glow.shouldRender = blockEntity.isLit
        super.render(blockEntity, partialTick, poseStack, bufferSource, packedLight, packedOverlay)
    }
}