package com.flooferland.showbiz

import com.flooferland.showbiz.entities.DecorEntity
import com.flooferland.showbiz.renderers.*
import com.flooferland.showbiz.types.GeoWorkaroundRenderHook
import com.flooferland.showbiz.types.updateindicator.DevUpdateIndicator
import com.mojang.blaze3d.vertex.PoseStack
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientBlockEntityEvents
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.client.player.LocalPlayer
import net.minecraft.client.renderer.MultiBufferSource

object ClientWorldRender {
    data class RenderContext(
        val ctx: WorldRenderContext,
        val mc: Minecraft,
        val level: ClientLevel,
        val player:LocalPlayer,
        val buffer: MultiBufferSource.BufferSource,
        val poseStack: PoseStack,
        val partialTicks: Float
    )

    private fun beforeEntities(ctx: RenderContext) {

    }

    private fun afterEntities(ctx: RenderContext) {
        StackPlacePreviewRenderer.render(ctx)
    }

    private fun afterTranslucent(ctx: RenderContext) {

    }

    private fun last(ctx: RenderContext) {
        DevUpdateIndicatorRenderer.render(ctx)
        JukeboxLyricRenderer.render(ctx)
        CollidePartEntityRenderer.render(ctx)
        ModelPartEntityRenderer.render(ctx)
        ProgrammerBlockEntityRenderer.render(ctx)
        BotEntityRenderer.render(ctx)
        ConnectionRenderer.draw(ctx)
        ConnectionRenderer.renderDeferred(ctx)
        CurtainBlockEntityRenderer.render(ctx)
        DebugDrawRenderer.render(ctx)
        DecorEntity.moveAll(ctx)
    }

    fun register() {
        // Tracking events
        ClientBlockEntityEvents.BLOCK_ENTITY_LOAD.register { entity, level ->

        }
        ClientBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register { entity, level ->
            DevUpdateIndicator.indicators.keys.remove(entity)
        }

        // Render events
        WorldRenderEvents.END.register { GeoWorkaroundRenderHook.inWorldPass = false }
        WorldRenderEvents.BEFORE_ENTITIES.register { ctx ->
            GeoWorkaroundRenderHook.inWorldPass = true
            render(ctx, ::beforeEntities)
        }
        WorldRenderEvents.AFTER_ENTITIES.register { ctx ->
            render(ctx, ::afterEntities)
        }
        WorldRenderEvents.AFTER_TRANSLUCENT.register { ctx ->
            render(ctx, ::afterTranslucent)
        }
        WorldRenderEvents.LAST.register { ctx ->
            render(ctx, ::last)
        }
    }

    private inline fun render(ctx: WorldRenderContext?, action: (ctx: RenderContext) -> Unit) {
        if (ctx == null) return
        val mc = Minecraft.getInstance() ?: return
        val player = mc.player ?: return
        val level = player.clientLevel ?: return
        val partialTick = ctx.tickCounter().getGameTimeDeltaPartialTick(true)
        val cam = ctx.camera() ?: return
        val poseStack = ctx.matrixStack() ?: return
        val buffer = mc.renderBuffers().bufferSource()

        poseStack.pushPose()
        poseStack.translate(-cam.position.x, -cam.position.y, -cam.position.z)
        try {
            val renderCtx = RenderContext(ctx = ctx, mc = mc, level = level, player = player, buffer = buffer, poseStack = poseStack, partialTicks = partialTick)
            action(renderCtx)
            buffer.endBatch()
        } catch (throwable: Throwable) {
            Showbiz.log.error("Render error", throwable)
            while (!poseStack.clear()) {
                poseStack.popPose()
            }
            return
        }
        poseStack.popPose()
    }
}