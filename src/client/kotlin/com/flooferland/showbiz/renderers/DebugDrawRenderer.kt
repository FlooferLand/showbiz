package com.flooferland.showbiz.renderers

import com.flooferland.showbiz.ShowbizClient
import com.flooferland.showbiz.types.math.Color4
import com.flooferland.showbiz.utils.DebugDraw
import com.flooferland.showbiz.utils.DrawUtils
import com.mojang.blaze3d.vertex.PoseStack
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.MultiBufferSource
import net.minecraft.client.renderer.RenderType

object DebugDrawRenderer {
    fun render(mc: Minecraft, buffer: MultiBufferSource.BufferSource, poseStack: PoseStack) {
        if (!DebugDraw.enabled) return

        val consumer = buffer.getBuffer(RenderType.gui())
        while (DebugDraw.queued.isNotEmpty()) {
            val task = DebugDraw.queued.peek() ?: break
            task.lingerSeconds -= ShowbizClient.getDeltaTime() * 0.1f
            if (task.lingerSeconds < 0.05f) {
                DebugDraw.queued.remove(task)
                continue
            }

            fun editColor(color: Int): Int {
                val opacity = if (task.lingerSeconds < 0.95) task.lingerSeconds * 0.8f else task.lingerSeconds
                return Color4.fromPacked(color).withOpacity(opacity).pack()
            }

            poseStack.pushPose()
            when (task) {
                is DebugDraw.RenderTask.Line -> DrawUtils.drawBoxLine(poseStack, consumer, task.start, task.end) { style ->
                    style.boxStyle {
                        it.color = editColor(task.color)
                        it.depth = task.depth
                    }
                }
                is DebugDraw.RenderTask.Text -> DrawUtils.drawText(poseStack, task.pos, task.text, buffer) { style ->
                    style.billboard = true
                    style.drawBackground = true
                }
                is DebugDraw.RenderTask.Box -> DrawUtils.drawBox(poseStack, consumer, task.bounds) { style ->
                    style.color = editColor(task.color)
                    style.normalShade = true
                    style.depth = task.depth
                }
            }
            poseStack.popPose()
        }
    }
}