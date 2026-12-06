package com.flooferland.showbiz.renderers

import com.flooferland.showbiz.blocks.base.FacingEntityBlock
import com.flooferland.showbiz.blocks.entities.ProgrammerBlockEntity
import com.flooferland.showbiz.types.entity.PlayerProgrammingData
import com.flooferland.showbiz.utils.DrawUtils
import com.flooferland.showbiz.utils.Extensions.gray
import com.flooferland.showbiz.utils.Extensions.literal
import com.flooferland.showbiz.utils.Extensions.plus
import com.flooferland.showbiz.utils.Extensions.plusAssign
import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.math.Axis
import net.minecraft.ChatFormatting
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.MultiBufferSource
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider
import net.minecraft.world.phys.Vec3

class ProgrammerBlockEntityRenderer(ctx: BlockEntityRendererProvider.Context) : BlockEntityRenderer<ProgrammerBlockEntity> {
    override fun render(entity: ProgrammerBlockEntity, partialTick: Float, poseStack: PoseStack, bufferSource: MultiBufferSource, packedLight: Int, packedOverlay: Int) {
        val facing = entity.blockState.getValue(FacingEntityBlock.FACING) ?: return

        if (entity.operators.isNotEmpty()) {
            val text = "Operators:\n".literal.gray
            for (operator in entity.operators) {
                val data = PlayerProgrammingData.getFromPlayer(operator)
                val format = if (data.heldKeys.any { it }) ChatFormatting.YELLOW else ChatFormatting.WHITE
                text += operator.name.copy().withStyle(format) + "\n"
            }

            poseStack.pushPose()
            poseStack.translate(0.5, 0.0, 0.5)
            poseStack.mulPose(Axis.YP.rotationDegrees(-facing.toYRot() + 180f))
            poseStack.translate(-0.5, 0.0, -0.5)
            DrawUtils.drawText(poseStack, Vec3(0.305, 0.7, 0.495), text) {
                it.maxWidth = 100
                it.scale = 0.35f
                it.rotation = 180f
                it.billboard = false
                it.drawBackground = false
                it.depth = true
                it.vAlign = 0f
            }
            poseStack.popPose()
        }
    }

    companion object {
        fun render(mc: Minecraft, buffer: MultiBufferSource.BufferSource, poseStack: PoseStack) {

        }
    }
}
