package com.flooferland.showbiz.renderers

import com.flooferland.showbiz.types.IStackPlacePreview
import com.flooferland.showbiz.utils.Extensions.getHeldItem
import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.blaze3d.vertex.VertexConsumer
import dev.ryanhcode.sable.companion.SableCompanion
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.LevelRenderer
import net.minecraft.client.renderer.MultiBufferSource
import net.minecraft.client.renderer.RenderType
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.Entity
import net.minecraft.world.item.ItemStack
import net.minecraft.world.phys.BlockHitResult
import org.joml.Vector3d
import kotlin.math.roundToInt

object StackPlacePreviewRenderer {
    private var lastStack: ItemStack = ItemStack.EMPTY
    private var cachedEntity: Entity? = null

    fun render(mc: Minecraft, buffer: MultiBufferSource.BufferSource, poseStack: PoseStack, partialTicks: Float) {
        val player = mc.player ?: return
        val level = mc.level ?: return
        val heldStack = player.getHeldItem { it.item is IStackPlacePreview } ?: run {
            if (!lastStack.isEmpty && player.getHeldItem { it != lastStack } != null) {
                player.displayClientMessage(Component.empty(), true)
            }
            lastStack = ItemStack.EMPTY
            return
        }
        val heldItem = heldStack.item as? IStackPlacePreview ?: return
        val hitResult = mc.hitResult as? BlockHitResult ?: return

        var entity = cachedEntity
        if (entity == null || heldStack != lastStack)
            entity = heldItem.getEntity(level, heldStack)
        if (entity == null) return
        heldItem.placeEntity(entity, hitResult.location, player)
        cachedEntity = entity

        val voxelX = ((entity.x - hitResult.blockPos.x) * 16.0).roundToInt().coerceIn(0, 16)
        val voxelZ = ((entity.z - hitResult.blockPos.z) * 16.0).roundToInt().coerceIn(0, 16)
        player.displayClientMessage(
            Component.literal("x:$voxelX z:$voxelZ rot:${entity.yRot % 180}"),
            true
        )

        // :3
        val texture = mc.entityRenderDispatcher.getRenderer(entity).getTextureLocation(entity)
        val transType = RenderType.entityTranslucent(texture)
        val transBuffer = MultiBufferSource { type ->
            if (type.format() != DefaultVertexFormat.NEW_ENTITY) return@MultiBufferSource buffer.getBuffer(type)
            val inner = buffer.getBuffer(transType)
            object : VertexConsumer by inner {
                override fun setColor(r: Int, g: Int, b: Int, a: Int): VertexConsumer {
                    return inner.setColor(r, g, b, (a * 0.4f).toInt())
                }
            }
        }

        val subLevel = SableCompanion.INSTANCE.getContainingClient(Vector3d(entity.position().toVector3f()))
        val pos = subLevel?.renderPose()?.transformPosition(entity.position()) ?: entity.position()
        val yaw = subLevel?.renderPose()?.orientation()?.y()?.toFloat() ?: 0f
        poseStack.pushPose()
        poseStack.translate(pos.x, pos.y, pos.z)
        try {
            mc.entityRenderDispatcher.render(
                entity,
                0.0, 0.0, 0.0,
                yaw,
                partialTicks, poseStack, transBuffer,
                LevelRenderer.getLightColor(level, hitResult.blockPos.above())
            )
        } finally {
            poseStack.popPose()
        }
        lastStack = heldStack
    }
}