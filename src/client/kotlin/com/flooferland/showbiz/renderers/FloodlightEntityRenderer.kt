package com.flooferland.showbiz.renderers

import com.flooferland.showbiz.entities.FloodlightEntity
import com.flooferland.showbiz.models.FloodlightModel
import com.flooferland.showbiz.renderers.base.GeoFixedEntityRenderer
import com.flooferland.showbiz.renderers.layers.BetterAutoGlowingGeoLayer
import com.mojang.blaze3d.vertex.PoseStack
import net.minecraft.client.renderer.MultiBufferSource
import net.minecraft.client.renderer.culling.Frustum
import net.minecraft.client.renderer.entity.EntityRendererProvider

class FloodlightEntityRenderer(ctx: EntityRendererProvider.Context) : GeoFixedEntityRenderer<FloodlightEntity>(ctx, FloodlightModel()) {
    val glow = BetterAutoGlowingGeoLayer(this)
    init { addRenderLayer(glow) }
    override fun shouldShowName(entity: FloodlightEntity) = false

    // Prevents the light from teleporting to 0 0 0 since the light position is gotten from the GeckoLib model
    override fun shouldRender(entity: FloodlightEntity, camera: Frustum, camX: Double, camY: Double, camZ: Double) =
        super.shouldRender(entity, camera, camX, camY, camZ)
                || entity.isLit || entity.clientValue > 0f

    override fun render(entity: FloodlightEntity, entityYaw: Float, partialTick: Float, poseStack: PoseStack, bufferSource: MultiBufferSource, packedLight: Int) {
        glow.shouldRender = entity.isLit
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight)
    }
}