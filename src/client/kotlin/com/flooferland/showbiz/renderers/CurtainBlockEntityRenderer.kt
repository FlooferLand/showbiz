package com.flooferland.showbiz.renderers

import com.flooferland.showbiz.ClientWorldRender
import com.flooferland.showbiz.ShowbizClient
import com.flooferland.showbiz.blocks.entities.CurtainBlockEntity
import com.flooferland.showbiz.utils.ClientExtensions.crosshairPickBlock
import com.flooferland.showbiz.utils.DrawUtils
import com.flooferland.showbiz.utils.lerp
import com.flooferland.showbiz.utils.rl
import com.flooferland.showbiz.utils.voxelSnap
import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.blaze3d.vertex.VertexConsumer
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
        val originalBox = box
        val box = if (fastGraphics) box else box.expandTowards(0.0, -lowerOffset, 0.0)
        val bottomBox = AABB(0.0, originalBox.bottomCenter.y, 0.0, 1.0, (originalBox.bottomCenter.y - lowerOffset), 1.0)

        val worldBox = box.move(entity.blockPos)
        val consumer = bufferSource.getBuffer(curtainRenderType)

        val endHeight = 0.25
        val endBox = AABB(0.0, 0.0, 0.0, 1.0, endHeight, 1.0)
            .move(0.0, -endHeight + box.bottomCenter.y + 0.005, 0.0)
        entity.bottom = box.bottomCenter.y

        val level = entity.level ?: return
        val neighbours = mutableSetOf<Direction>().also { set ->
            for (dir in listOf(Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST)) {
                val pos = entity.blockPos.relative(dir)
                val neighbour = level.getBlockEntity(pos) as? CurtainBlockEntity ?: continue
                if (neighbour.findLength() < entity.findLength()) continue

                val neighbourRaise = neighbour.clientAnimRaise + neighbour.clientPlayerRaise
                val raise = entity.clientAnimRaise + entity.clientPlayerRaise
                if (abs(neighbourRaise - raise) > 0.01 && neighbourRaise > raise) continue
                set += dir
            }
        }

        fun draw(consumer: VertexConsumer, part: AABB, tint: Int, up: Boolean = false, down: Boolean = false, sidesOnly: Boolean = false, preventZFight: Boolean = false, hiddenSides: Set<Direction> = emptySet()) {
            val box = if (preventZFight) part.deflate(0.0001, 0.0, 0.0001) else part
            DrawUtils.drawBox(poseStack, consumer, box) {
                it.packedLight = packedLight
                it.packedOverlay = packedOverlay
                it.color = tint
                it.faces = DrawUtils.BoxStyle.Faces(
                    north = Direction.NORTH !in hiddenSides,
                    south = Direction.SOUTH !in hiddenSides,
                    west = Direction.WEST !in hiddenSides,
                    east = Direction.EAST !in hiddenSides,
                    up = !sidesOnly && up,
                    down = !sidesOnly && down
                )
            }
        }

        if (fastGraphics) {
            draw(
                consumer,
                box,
                color,
                up = !drawSidesOnly && if (cullVertical) camera.position.y >= worldBox.maxY else true,
                down = !drawSidesOnly && if (cullVertical) camera.position.y <= worldBox.minY else true
            )
        } else {
            // Curtain body
            draw(
                consumer,
                originalBox,
                color,
                hiddenSides = neighbours,
                up = !drawSidesOnly && if (cullVertical) camera.position.y >= worldBox.maxY else true,
                down = true
            )

            // Sides
            draw(
                consumer,
                bottomBox,
                color,
                hiddenSides = neighbours,
                preventZFight = true,
                down = false
            )
        }

        draw(bufferSource.getBuffer(endRenderType), endBox, endColor, sidesOnly = true, hiddenSides = neighbours, preventZFight = true)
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