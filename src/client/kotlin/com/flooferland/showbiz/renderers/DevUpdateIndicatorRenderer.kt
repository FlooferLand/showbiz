package com.flooferland.showbiz.renderers

import com.flooferland.showbiz.ShowbizClient
import com.flooferland.showbiz.blocks.base.FacingEntityBlock
import com.flooferland.showbiz.types.math.Color4l
import com.flooferland.showbiz.types.updateindicator.DevUpdateIndicator
import com.flooferland.showbiz.types.updateindicator.DevUpdateIndicator.Companion.TRACKER_MAX
import com.flooferland.showbiz.utils.ClientExtensions.translateVoxel
import com.flooferland.showbiz.utils.DrawUtils
import com.flooferland.showbiz.utils.Extensions.bytesToFriendlySize
import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.math.Axis
import net.minecraft.ChatFormatting
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.client.renderer.MultiBufferSource
import net.minecraft.client.renderer.RenderType
import net.minecraft.network.chat.Component
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import kotlin.jvm.optionals.getOrNull

object DevUpdateIndicatorRenderer {
    fun makeColor(state: DevUpdateIndicator.ConfigureState): Color4l {
        val color = Color4l.BLACK
        color += Color4l.RED.lerp(Color4l.BLACK, state.connectionTracker / TRACKER_MAX.toFloat())
        color += Color4l.GREEN.lerp(Color4l.BLACK, state.nbtTracker / TRACKER_MAX.toFloat())
        color *= color
        return color
    }

    fun render(mc: Minecraft, buffer: MultiBufferSource.BufferSource, poseStack: PoseStack) {
        if (!DevUpdateIndicator.isEnabled()) return

        val size = 0.125

        DevUpdateIndicator.indicators.entries.removeIf { it.key.isRemoved }
        for ((entity, indicator) in DevUpdateIndicator.indicators) {
            val level = entity.level as? ClientLevel ?: continue
            val state = indicator.state
            val entityPos = Vec3(entity.blockPos.x.toDouble(), entity.blockPos.y.toDouble(), entity.blockPos.z.toDouble())
            val localPos = state.pos ?: continue
            val facing = entity.blockState.getOptionalValue(FacingEntityBlock.FACING).getOrNull()

            state.color = state.color.lerp(makeColor(state), 0.8f * ShowbizClient.getDeltaTime())

            run { // Drawing size text
                if (!mc.debugOverlay.showDebugScreen()) return@run
                val color = Color4l.WHITE * (state.color.luminance.toFloat() * 2f).coerceIn(0.1f, 1f)
                val text = Component.empty()
                    .append(Component.literal("Last received:\n").withStyle(ChatFormatting.GRAY))
                    .append(Component.literal(state.sizeBytes.bytesToFriendlySize()).withColor(color.toSRGB().pack()))
                DrawUtils.drawText(poseStack, entity.blockPos.center, text) { style ->
                    style.scale = 0.6f
                    style.billboard = true
                    style.depth = false
                }
            }

            // Drawing the box
            val consumer = buffer.getBuffer(RenderType.gui())
            poseStack.pushPose()
            poseStack.translate(entityPos.x, entityPos.y, entityPos.z)
            facing?.let { facing ->
                poseStack.translate(0.5, 0.0, 0.5)
                poseStack.mulPose(Axis.YP.rotationDegrees(-facing.toYRot() + 180f))
                poseStack.translate(-0.5, 0.0, -0.5)
            }
            poseStack.translateVoxel(localPos.x, localPos.y, localPos.z)
            poseStack.translate(0.0, 0.0, 0.0015) // Prevents clipping
            DrawUtils.drawBox(poseStack, consumer, AABB.ofSize(Vec3.ZERO, size, size, 0.01)) {
                it.color = state.color.toSRGB().pack()
                it.normalShade = true
            }
            poseStack.popPose()

            // Resetting
            if (state.connectionTracker == 0) {
                state.connectionTracker = TRACKER_MAX
            }
            if (state.nbtTracker == 0) {
                state.nbtTracker = TRACKER_MAX
            }
        }
    }
}