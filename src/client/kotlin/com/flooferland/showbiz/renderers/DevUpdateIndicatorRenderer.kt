package com.flooferland.showbiz.renderers

import com.flooferland.showbiz.blocks.base.FacingEntityBlock
import com.flooferland.showbiz.types.math.Color4
import com.flooferland.showbiz.types.updateindicator.DevUpdateIndicator
import com.flooferland.showbiz.utils.ClientExtensions.translateVoxel
import com.flooferland.showbiz.utils.DrawUtils
import com.flooferland.showbiz.utils.ShowbizEnv
import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.math.Axis
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.MultiBufferSource
import net.minecraft.client.renderer.RenderType
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import kotlin.jvm.optionals.getOrNull

object DevUpdateIndicatorRenderer {
    fun render(mc: Minecraft, buffer: MultiBufferSource.BufferSource, poseStack: PoseStack) {
        if (!ShowbizEnv.isDev()) return

        val consumer = buffer.getBuffer(RenderType.gui())
        val size = 0.066
        val trackerMax = 20

        DevUpdateIndicator.indicators.entries.removeIf { it.key.isRemoved }
        for ((entity, indicator) in DevUpdateIndicator.indicators) {
            val state = indicator.state
            val entityPos = Vec3(entity.blockPos.x.toDouble(), entity.blockPos.y.toDouble(), entity.blockPos.z.toDouble())
            val localPos = state.pos ?: continue
            val facing = entity.blockState.getOptionalValue(FacingEntityBlock.FACING).getOrNull()

            var color = when {
                state.connectionTracker > 0 -> Color4.RED
                state.nbtTracker > 0 -> Color4.GREEN
                else -> Color4.BLACK
            }
            color = color.darken(
                ((state.connectionTracker + state.nbtTracker) / 2) / trackerMax.toFloat()
            )

            poseStack.pushPose()
            poseStack.translate(entityPos.x, entityPos.y, entityPos.z)
            facing?.let { facing ->
                poseStack.translate(0.5, 0.0, 0.5)
                poseStack.mulPose(Axis.YP.rotationDegrees(-facing.toYRot() + 180f))
                poseStack.translate(-0.5, 0.0, -0.5)
            }
            poseStack.translateVoxel(localPos.x, localPos.y, localPos.z)
            poseStack.translate(0.0, 0.0, 0.0015) // Prevents clipping
            DrawUtils.drawBox(poseStack, consumer, AABB(-size, -size, 0.0, size, size, 0.0)) {
                it.color = color.pack()
                it.normalShade = true
            }
            poseStack.popPose()

            if (state.connectionTracker == 0) {
                state.connectionTracker = trackerMax
            }
            if (state.nbtTracker == 0) {
                state.nbtTracker = trackerMax
            }
        }
    }
}