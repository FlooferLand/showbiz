package com.flooferland.showbiz.renderers

import com.flooferland.showbiz.ClientWorldRender
import com.flooferland.showbiz.ShowbizClient
import com.flooferland.showbiz.blocks.entities.CurtainBlockEntity
import com.flooferland.showbiz.utils.ClientExtensions.crosshairPickBlock
import com.flooferland.showbiz.utils.DrawUtils
import com.flooferland.showbiz.utils.Extensions.forAllBoxes
import com.flooferland.showbiz.utils.lerp
import com.flooferland.showbiz.utils.rl
import com.flooferland.showbiz.utils.voxelSnap
import com.mojang.blaze3d.vertex.PoseStack
import net.minecraft.client.GraphicsStatus
import net.minecraft.client.Minecraft
import net.minecraft.client.player.AbstractClientPlayer
import net.minecraft.client.renderer.MultiBufferSource
import net.minecraft.client.renderer.RenderType
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.network.chat.Component
import net.minecraft.util.CommonColors
import net.minecraft.util.FastColor
import net.minecraft.world.phys.AABB
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

class CurtainBlockEntityRenderer(val context: BlockEntityRendererProvider.Context) : BlockEntityRenderer<CurtainBlockEntity> {
    val curtainRenderType get() = RenderType.entityTranslucent(rl("textures/block/curtain_block.png"))!!
    val endRenderType get() = RenderType.entityTranslucent(rl("textures/block/curtain_block_end.png"))!!

    fun getOpenDistance(pos: BlockPos, center: BlockPos): Double {
        val dx = (pos.x - center.x).toDouble()
        val dz = (pos.z - center.z).toDouble()
        return sqrt(dx * dx + dz * dz)
    }

    fun getPlayerInside(worldBox: AABB): AbstractClientPlayer? {
        val minecraft = Minecraft.getInstance() ?: return null
        val players = minecraft.level?.players() ?: return null
        return players.firstOrNull() { !it.isSpectator && it.boundingBox.intersects(worldBox) }
    }

    override fun render(entity: CurtainBlockEntity, partialTick: Float, poseStack: PoseStack, bufferSource: MultiBufferSource, packedLight: Int, packedOverlay: Int) {
        val player = Minecraft.getInstance().player ?: return

        val rails = entity.connectedCurtains
        val center = entity.centerCurtain
        var maxDist = 1.0
        if (center != null) {
            maxDist = rails.maxOfOrNull { getOpenDistance(it, center) } ?: 1.0
        }

        val alpha = 250
        val randomY = abs(sin((entity.blockPos.x + entity.blockPos.y + entity.blockPos.z).toFloat()))
        val randomColor = FastColor.ARGB32.color(255 - (randomY * 30).toInt(), 255 - (randomY * 30).toInt(), 255 - (randomY * 30).toInt())
        val color = FastColor.ARGB32.multiply(entity.color, randomColor).let { FastColor.ARGB32.color(alpha, it) }
        val endColor = randomColor.let { FastColor.ARGB32.color(alpha, it) }

        // Group cube
        run {
            val box = AABB(-0.2, 0.0, -0.2, 0.2, 0.001, 0.2).move(0.5, 1.0, 0.5)
            val worldBox = box.move(entity.blockPos)
            val camera = Minecraft.getInstance().gameRenderer.mainCamera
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
        val length = entity.findLength() - 1.0
        var box = entity.getBounds().move(0.0, -0.0005, 0.0)
        val worldBox = box.move(entity.blockPos)
        val playerInside = getPlayerInside(worldBox)

        val ignoreCenter = 0.6
        val openDistance = if (center != null) (getOpenDistance(entity.blockPos, center) - ignoreCenter).coerceAtLeast(0.0) else 0.0
        val openProgress = ((entity.openAmount * (maxDist + 2.0) - openDistance) / 2.0)
            .coerceIn(0.0, 1.0)

        val intersect = if (playerInside != null) playerInside.boundingBox.ysize - (worldBox.minY - playerInside.y) + 0.15 else 0.0
        entity.clientPlayerRaise = when {
            entity.isOpen -> max(entity.clientPlayerRaise, 0.0)
            playerInside == null -> lerp(entity.clientPlayerRaise, 0.0, 0.1 * ShowbizClient.getDeltaTime())
            playerInside == player -> intersect
            else -> lerp(entity.clientPlayerRaise, intersect, 0.4 * ShowbizClient.getDeltaTime())
        }

        val openAnimation = voxelSnap((length + 0.5) * openProgress, step = 4.0)
        entity.clientAnimRaise = voxelSnap(entity.clientPlayerRaise) + openAnimation
        box = box.setMinY((-length + entity.clientAnimRaise).coerceAtMost(0.5))
        //endregion

        // Rendering the curtain
        poseStack.pushPose()
        renderCurtainSection(
            poseStack,
            bufferSource,
            entity = entity,
            packedLight = packedLight,
            packedOverlay = packedOverlay,
            color = color,
            endColor = endColor,
            randomY = randomY,
            box = box
        )
        poseStack.popPose()
    }

    fun renderCurtainSection(
        poseStack: PoseStack,
        bufferSource: MultiBufferSource,
        entity: CurtainBlockEntity,
        color: Int,
        endColor: Int,
        randomY: Float,
        box: AABB,
        packedOverlay: Int,
        packedLight: Int,
        drawSidesOnly: Boolean = false,
        cullVertical: Boolean = false,
    ) {
        val camera = Minecraft.getInstance().gameRenderer.mainCamera
        val fastGraphics = Minecraft.getInstance()?.options?.graphicsMode()?.get() == GraphicsStatus.FAST

        val lowerOffset = voxelSnap(randomY * 0.2)
        val box = if (fastGraphics) box else box.expandTowards(0.0, -lowerOffset, 0.0)

        entity.bottom = box.bottomCenter.y

        val culled = entity.getCulled()
        val connecting = entity.getConnecting()

        connecting.forAllBoxes { box ->
            DrawUtils.drawBox(poseStack, bufferSource.getBuffer(curtainRenderType), box) {
                it.packedLight = packedLight
                it.packedOverlay = packedOverlay
                it.color = color
                it.faces.disable(culled)
            }

            val endBox = box
                .contract(0.0, box.minY - 0.8, 0.0)
                .move(0.0, box.minY - 1.0, 0.0)
                .inflate(0.001, 0.0, 0.001)
            DrawUtils.drawBox(poseStack, bufferSource.getBuffer(endRenderType), endBox) {
                it.packedLight = packedLight
                it.packedOverlay = packedOverlay
                it.color = CommonColors.WHITE
                it.faces.disable(culled + listOf(Direction.UP, Direction.DOWN))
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

                DrawUtils.drawText(poseStack, curtainPos.bottomCenter, text, buffer) { it.scale = 0.9f - zoom }
            }
        }
    }
}