package com.flooferland.showbiz.renderers

import com.flooferland.showbiz.ClientWorldRender
import com.flooferland.showbiz.ShowbizClient
import com.flooferland.showbiz.blocks.entities.CurtainBlockEntity
import com.flooferland.showbiz.utils.ClientExtensions.crosshairPickBlock
import com.flooferland.showbiz.utils.DrawUtils
import com.flooferland.showbiz.utils.Extensions.forAllBoxes
import com.flooferland.showbiz.utils.lerp
import com.flooferland.showbiz.utils.rl
import com.mojang.blaze3d.vertex.PoseStack
import net.minecraft.client.Minecraft
import net.minecraft.client.player.AbstractClientPlayer
import net.minecraft.client.renderer.MultiBufferSource
import net.minecraft.client.renderer.RenderType
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider
import net.minecraft.core.Direction
import net.minecraft.network.chat.Component
import net.minecraft.util.CommonColors
import net.minecraft.util.FastColor
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec2
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

class CurtainBlockEntityRenderer(val context: BlockEntityRendererProvider.Context) : BlockEntityRenderer<CurtainBlockEntity> {
    val curtainRenderType = RenderType.entityTranslucent(rl("textures/block/curtain_block.png"))!!
    val endRenderType = RenderType.entityTranslucent(rl("textures/block/curtain_block_end.png"))!!

    fun getPlayerInside(worldBox: AABB): AbstractClientPlayer? {
        val mc = Minecraft.getInstance() ?: return null
        val players = mc.level?.players()?.sortedBy { it.y } ?: return null
        return players.firstOrNull() { !it.isSpectator && it.boundingBox.intersects(worldBox) }
    }

    override fun render(entity: CurtainBlockEntity, partialTick: Float, poseStack: PoseStack, bufferSource: MultiBufferSource, packedLight: Int, packedOverlay: Int) {
        val mc = Minecraft.getInstance() ?: return
        val player = mc.player ?: return
        val camera = mc.gameRenderer.mainCamera
        val length = entity.findLength()

        val alpha = 250
        val randomSeed = abs(sin((entity.blockPos.x + entity.blockPos.y + entity.blockPos.z).toFloat()))
        val randomColor = FastColor.ARGB32.color(255 - (randomSeed * 10).toInt(), 255 - (randomSeed * 10).toInt(), 255 - (randomSeed * 10).toInt())
        val color = FastColor.ARGB32.multiply(entity.color, randomColor).let { FastColor.ARGB32.color(alpha, it) }

        // Group cube
        run {
            val box = AABB(-0.2, 0.0, -0.2, 0.2, 0.001, 0.2).move(0.5, 1.0, 0.5)
            val worldBox = box.move(entity.blockPos)
            if (camera.position.y >= worldBox.maxY) {
                DrawUtils.drawBox(poseStack, bufferSource.getBuffer(curtainRenderType), box) {
                    it.packedLight = packedLight
                    it.packedOverlay = packedOverlay
                    it.color = entity.getGroupColor()
                    it.faces.set(Direction.UP)
                }
            }
        }

        //region Curtain animation
        val worldBox = entity.getBounds().move(entity.blockPos.bottomCenter)
        val playerInside = getPlayerInside(worldBox)

        // For VR support I should probably make a bound around the camera rather than using the player body
        val intersect = if (playerInside != null) playerInside.boundingBox.ysize - (worldBox.minY - playerInside.y) + 0.35 else 0.0
        entity.clientPlayerRaise = when {
            entity.isOpen && entity.openAmount < 0.9 -> max(entity.clientPlayerRaise, 0.0)
            entity.isOpen -> 0.0
            playerInside == null -> lerp(entity.clientPlayerRaise, 0.0, 0.1 * ShowbizClient.getDeltaTime())
            playerInside == player && !camera.isDetached -> intersect
            else -> lerp(entity.clientPlayerRaise, intersect, 0.4 * ShowbizClient.getDeltaTime())
        }.coerceAtMost(length - 0.5)
        //endregion

        // Rendering the curtain
        run {
            val culled = entity.getCulled()
            val renderShape = entity.getRenderShape()

            val curtainConsumer = bufferSource.getBuffer(curtainRenderType)
            renderShape.forAllBoxes { box ->
                DrawUtils.drawBox(poseStack, curtainConsumer, box) {
                    it.packedLight = packedLight
                    it.packedOverlay = packedOverlay
                    it.color = color
                    it.faces.disable(culled)
                    it.uv.pos1 = Vec2(0f, 0f)
                    it.uv.pos2 = Vec2(0.5f, 1f)
                }
            }

            val endConsumer = bufferSource.getBuffer(endRenderType)
            renderShape.forAllBoxes { box ->
                val zclip = 0.0001
                val endBox = box
                    .contract(0.0, box.minY - 0.8, 0.0)
                    .move(0.0, -box.ysize + zclip, 0.0)
                    .inflate(zclip, zclip, zclip)
                DrawUtils.drawBox(poseStack, endConsumer, endBox) {
                    it.packedLight = packedLight
                    it.packedOverlay = packedOverlay
                    it.color = CommonColors.WHITE
                    it.faces.disable(culled + listOf(Direction.UP, Direction.DOWN))
                    // it.uv.pos1 = Vec2(0.5f, 0f)
                    // it.uv.pos2 = Vec2(1f, 1f)
                }
            }
        }
    }

    companion object {
        var zoom = 0f

        // Drawing group text
        // Rendered as in the world last render event otherwise curtains draw over it
        fun render(ctx: ClientWorldRender.RenderContext) = with(ctx) {
            val blockEntity = run {
                if (!player.isCrouching) return@run null
                val blockPos = mc.crosshairPickBlock ?: return@run null
                level.getBlockEntity(blockPos) as? CurtainBlockEntity ?: return@run null
            }
            if (blockEntity == null) {
                zoom = 0.15f
                return@with
            }
            if (zoom > 0f) {
                zoom = (zoom - (mc.timer.realtimeDeltaTicks * 0.08f)).coerceAtLeast(0f)
            }

            val curtains = blockEntity.findConnectedCurtains(ignoreGroups = true, updateCache = false)
            for (curtainPos in curtains) {
                val curtain = level.getBlockEntity(curtainPos) as? CurtainBlockEntity ?: continue
                val text = Component.literal("+").append("\n")
                    .append(Component.literal("Group ${curtain.group}\n").withColor(curtain.getGroupColor()))
                    .append(Component.literal("-"))

                DrawUtils.drawText(poseStack, curtainPos.center, text, buffer) { it.scale = 0.9f - zoom }
            }
        }
    }
}