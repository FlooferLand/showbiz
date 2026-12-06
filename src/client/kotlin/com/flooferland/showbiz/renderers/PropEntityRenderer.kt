package com.flooferland.showbiz.renderers

import com.flooferland.showbiz.entities.PropEntity
import com.flooferland.showbiz.models.PropModel
import com.flooferland.showbiz.types.math.Color4
import com.flooferland.showbiz.utils.DrawUtils
import com.mojang.blaze3d.vertex.PoseStack
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.MultiBufferSource
import net.minecraft.client.renderer.RenderType
import net.minecraft.client.renderer.culling.Frustum
import net.minecraft.client.renderer.entity.EntityRendererProvider
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import software.bernie.geckolib.renderer.GeoEntityRenderer

class PropEntityRenderer(ctx: EntityRendererProvider.Context) : GeoEntityRenderer<PropEntity>(ctx, PropModel<PropEntity>()) {
    override fun shouldShowName(entity: PropEntity) = false
    override fun shouldRender(livingEntity: PropEntity, camera: Frustum, camX: Double, camY: Double, camZ: Double): Boolean {
        return true
    }
    override fun render(entity: PropEntity, entityYaw: Float, partialTick: Float, poseStack: PoseStack, bufferSource: MultiBufferSource, packedLight: Int) {
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight)

        val minecraft = Minecraft.getInstance() ?: return
        val player = minecraft.player ?: return
        if (minecraft.crosshairPickEntity == entity && !minecraft.options.hideGui && player.isCrouching) {
            val consumer = bufferSource.getBuffer(RenderType.gui())
            val box = AABB.ofSize(Vec3.ZERO, entity.bbWidth.toDouble(), entity.bbHeight.toDouble(), entity.bbWidth.toDouble())
                .move(0.0, entity.bbHeight / 2.0, 0.0)
            DrawUtils.drawBox(poseStack, consumer, box) { style ->
                style.color = Color4.RED.withOpacity(0.3f).pack()
            }
        }
    }
}