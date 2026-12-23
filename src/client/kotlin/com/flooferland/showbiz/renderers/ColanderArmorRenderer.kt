package com.flooferland.showbiz.renderers

import com.flooferland.showbiz.items.ColanderItem
import com.flooferland.showbiz.models.ColanderModel
import com.flooferland.showbiz.registry.ModComponents
import com.flooferland.showbiz.utils.ClientExtensions.translateVoxel
import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.blaze3d.vertex.VertexConsumer
import com.mojang.math.Axis
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.MultiBufferSource
import net.minecraft.client.renderer.RenderType
import net.minecraft.world.item.ItemDisplayContext
import net.minecraft.world.item.ItemStack
import software.bernie.geckolib.cache.`object`.BakedGeoModel
import software.bernie.geckolib.renderer.GeoArmorRenderer
import software.bernie.geckolib.util.Color

class ColanderArmorRenderer : GeoArmorRenderer<ColanderItem>(ColanderModel()) {
    override fun preRender(poseStack: PoseStack, animatable: ColanderItem, model: BakedGeoModel?, bufferSource: MultiBufferSource?, buffer: VertexConsumer?, isReRender: Boolean, partialTick: Float, packedLight: Int, packedOverlay: Int, colour: Int) {
        super.preRender(poseStack, animatable, model, bufferSource, buffer, isReRender, partialTick, packedLight, packedOverlay, colour)
    }

    override fun renderFinal(poseStack: PoseStack, animatable: ColanderItem, model: BakedGeoModel, bufferSource: MultiBufferSource, buffer: VertexConsumer?, partialTick: Float, packedLight: Int, packedOverlay: Int, colour: Int) {
        super.renderFinal(poseStack, animatable, model, bufferSource, buffer, partialTick, packedLight, packedOverlay, colour)
    }

    override fun postRender(poseStack: PoseStack, animatable: ColanderItem, model: BakedGeoModel, bufferSource: MultiBufferSource, buffer: VertexConsumer?, isReRender: Boolean, partialTick: Float, packedLight: Int, packedOverlay: Int, colour: Int) {
        super.postRender(poseStack, animatable, model, bufferSource, buffer, isReRender, partialTick, packedLight, packedOverlay, colour)
    }

    override fun getRenderColor(animatable: ColanderItem, partialTick: Float, packedLight: Int): Color {
        val comp = currentStack?.get(ModComponents.Colander.type) ?: return Color.WHITE
        return Color.ofOpaque(comp.color)
    }

    override fun actuallyRender(poseStack: PoseStack, animatable: ColanderItem, model: BakedGeoModel, renderType: RenderType?, bufferSource: MultiBufferSource, buffer: VertexConsumer?, isReRender: Boolean, partialTick: Float, packedLight: Int, packedOverlay: Int, colour: Int) {
        super.actuallyRender(poseStack, animatable, model, renderType, bufferSource, buffer, isReRender, partialTick, packedLight, packedOverlay, colour)

        val mc = Minecraft.getInstance() ?: return
        val level = mc.level ?: return
        val stack = currentStack ?: return
        val comp = stack.get(ModComponents.Colander.type) ?: return

        fun renderDecor(poseStack: PoseStack, stack: ItemStack, degrees: Float) {
            poseStack.pushPose()
            val scale = 0.35f
            val distance = 0.75
            val height = 1.8

            // Placing on the head
            poseStack.scale(scale, scale, scale)
            poseStack.mulPose(Axis.YP.rotationDegrees(180f + degrees))
            poseStack.translateVoxel(0.0, height, distance)

            // Rendering
            mc.itemRenderer.renderStatic(stack, ItemDisplayContext.FIXED, packedLight, packedOverlay, poseStack, bufferSource, level, 0)
            poseStack.popPose()
        }

        poseStack.pushPose()
        baseModel.head.translateAndRotate(poseStack)
        poseStack.scale(-1f, -1f, 1f)
        comp.north?.let { renderDecor(poseStack, it, 0f) }
        comp.south?.let { renderDecor(poseStack, it, 180f) }
        comp.east?.let { renderDecor(poseStack, it, -90f) }
        comp.west?.let { renderDecor(poseStack, it, 90f) }
        poseStack.popPose()
    }
}
