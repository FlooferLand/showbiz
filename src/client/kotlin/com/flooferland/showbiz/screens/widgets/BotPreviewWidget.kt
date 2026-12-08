package com.flooferland.showbiz.screens.widgets

import com.flooferland.showbiz.Showbiz
import com.flooferland.showbiz.ShowbizClient
import com.flooferland.showbiz.addons.data.AddonBotEntry
import com.flooferland.showbiz.addons.data.AddonManifestData
import com.flooferland.showbiz.models.BaseBotModel
import com.flooferland.showbiz.registry.ModSounds
import com.flooferland.showbiz.types.BotPreviewAnimatable
import com.flooferland.showbiz.types.IBot
import com.flooferland.showbiz.types.ResourceId
import com.flooferland.showbiz.types.math.Color4
import com.flooferland.showbiz.utils.ClientExtensions.pushAndPop
import com.flooferland.showbiz.utils.Extensions.gray
import com.flooferland.showbiz.utils.Extensions.literal
import com.flooferland.showbiz.utils.Extensions.literalParens
import com.flooferland.showbiz.utils.Extensions.plus
import com.flooferland.showbiz.utils.Extensions.white
import com.flooferland.showbiz.utils.lerp
import com.flooferland.showbiz.utils.rlCustom
import com.mojang.blaze3d.platform.Lighting
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.math.Axis
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.client.renderer.LightTexture
import net.minecraft.client.renderer.MultiBufferSource
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.client.sounds.SoundManager
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.Style
import net.minecraft.util.CommonColors
import net.minecraft.util.FormattedCharSequence
import software.bernie.geckolib.cache.`object`.BakedGeoModel
import software.bernie.geckolib.renderer.GeoRenderer
import kotlin.jvm.optionals.getOrNull
import kotlin.math.sin
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class BotPreviewWidget(x: Int, y: Int, width: Int, height: Int) : AbstractWidget(x, y, width, height, Component.empty()) {
    override fun updateWidgetNarration(narrationElementOutput: NarrationElementOutput) = Unit

    var addonId: String? = null
    var botId: ResourceId? = null
    var botVariant: String = IBot.DEFAULT_VARIANT
    var scale = 50f
    val previewBotAnimatable = BotPreviewAnimatable(null)
    val previewBotModel = BaseBotModel<BotPreviewAnimatable>()
    val previewBotRenderer = object : GeoRenderer<BotPreviewAnimatable> {
        override fun getGeoModel() = previewBotModel
        override fun getAnimatable() = previewBotAnimatable
        override fun fireCompileRenderLayersEvent() {}
        override fun firePreRenderEvent(poseStack: PoseStack?, model: BakedGeoModel?, bufferSource: MultiBufferSource?, partialTick: Float, packedLight: Int) = true
        override fun firePostRenderEvent(poseStack: PoseStack?, model: BakedGeoModel?, bufferSource: MultiBufferSource?, partialTick: Float, packedLight: Int) {}
        override fun updateAnimatedTextureFrame(animatable: BotPreviewAnimatable?) {}
    }

    var bots = mutableMapOf<ResourceId, AddonBotEntry>()

    private val depth = 100.0

    private var rotation = 0f
    private var rotationTarget = 0f

    private var spinSound: SimpleSoundInstance? = null
    private var spinStart = 0L

    fun reset() {
        rotation = 0f
        rotationTarget = 0f
    }

    fun renderBot(bot: AddonBotEntry?, guiGraphics: GuiGraphics, width: Int, height: Int, mouseX: Int, mouseY: Int, partialTick: Float) {
        if (botId == null) return
        val delta = ShowbizClient.getDeltaTime()
        val model = previewBotModel
        val renderer = previewBotRenderer
        val animatable = previewBotAnimatable
        animatable.botId = botId
        animatable.botVariant = botVariant

        guiGraphics.enableScissor(x, y, x + width, y + height)
        guiGraphics.fill(x, y, x + width, y + height, 0x88000000.toInt())

        var rotateDir = 0f
        if (isHovered && Minecraft.getInstance().isWindowActive) {
            val pad = this.width * 0.1
            val onLeft = mouseX < x + (width / 2) - pad
            val onRight = mouseX > x + (width / 2) + pad
            rotateDir = if (onLeft) -1f else if (onRight) 1f else 0f
            if (rotateDir < 0f) {
                guiGraphics.fill(x, y, x + 2, y + height, CommonColors.WHITE)
            } else if (rotateDir > 0f) {
                guiGraphics.fill((x + width) - 2, y, x + width, y + height, CommonColors.WHITE)
            }
            if (onLeft || onRight) {
                if (spinStart == 0L)
                    spinStart = System.currentTimeMillis()
            }
        }

        if (!isHovered || rotateDir == 0f) {
            spinStart = 0L
        }
        rotationTarget += (rotateDir * 3f)
        rotation = lerp(rotation, rotationTarget, 0.2f * delta)

        // val aspect = this.width / this.height
        // val scale = scale - (aspect.coerceIn(0, 4) * 8)
        val bounds = model.getBounds()
        // val scale = scale * (bounds?.let { 2f - (((it.x + it.y) / 2f) * 0.2f) } ?: 1f)

        val heightOffset = (bot?.oldScale?.let { if (it) 5 else null } ?: 0)
        val poseStack = guiGraphics.pose()
        poseStack.pushAndPop {
            translate(
                x.toDouble() + (width / 2),
                y.toDouble() + (height / 1.5) + heightOffset + (((bounds?.y ?: 0f) / 2) * 15f),
                depth
            )
            scale(scale, -scale, scale)
            mulPose(Axis.XP.rotationDegrees(15f))
            mulPose(Axis.YP.rotationDegrees(180f + 25f + rotation))

            Lighting.setupLevel()
            val texture = model.getTextureResource(animatable)
            val renderType = model.getRenderType(animatable, texture) ?: return@pushAndPop
            val buffer = guiGraphics.bufferSource().getBuffer(renderType)
            renderer.defaultRender(poseStack, animatable, guiGraphics.bufferSource(), renderType, buffer, 0f, partialTick, LightTexture.FULL_BRIGHT)
            guiGraphics.bufferSource().endBatch(renderType)
        }
        resetRender(guiGraphics)
    }

    fun resetRender(guiGraphics: GuiGraphics) {
        Lighting.setupForFlatItems()
        RenderSystem.defaultBlendFunc()
        guiGraphics.disableScissor()
    }

    fun viewCategory(category: String?) {
        botId = null
        addonId = category
    }

    override fun renderWidget(guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        val font = Minecraft.getInstance()?.font ?: return
        val bot = bots[botId]
        val thing = DisplayInfo.from(bot ?: addonId?.let { ShowbizClient.addons[it]?.manifest?.addon }) ?: return

        // Very scuffed place to render bot information because it's not even inside the bounds of the widget but fuck you
        // - Floof

        val color = CommonColors.WHITE
        val maxWidth = width - 12
        val headerColor = 0xFFBABABA.toInt()
        val afterHeaderSep = font.lineHeight + 2
        val blockEndSep = font.lineHeight / 2 + 2
        val lineSep = 2
        var yOffset = y + height + 5

        // Title
        val title = thing.name.literalParens()
        font.split(title, maxWidth).forEach { line ->
            guiGraphics.drawString(font, line, x, yOffset, color)
            yOffset += font.lineHeight
        }
        yOffset += blockEndSep

        // Description
        if (thing.description.isNotEmpty()) {
            val playerName = Minecraft.getInstance()?.player?.gameProfile?.name

            guiGraphics.drawString(font, "Description", x, yOffset, headerColor)
            yOffset += afterHeaderSep
            for (line in thing.description.trim().lines()) {
                // For Uncle Klunk
                val line = line.replace($$"$PLAYER_NAME", playerName ?: "everyone")

                val text = Component.literal(line.trimStart())
                for (text in font.split(text, maxWidth)) {
                    guiGraphics.drawString(font, text, x, yOffset, color)
                    yOffset += font.lineHeight
                }
                yOffset += lineSep
            }
            yOffset += blockEndSep

            // Authors
            guiGraphics.drawString(font, "Authors", x, yOffset, headerColor)
            yOffset += afterHeaderSep
            thing.authors.forEach { author ->
                val text = "- ".literal.gray + author.literal.white
                for ((i, line) in font.split(text, maxWidth).withIndex()) {
                    val line = if (i > 0) FormattedCharSequence.composite(FormattedCharSequence.forward("  ", Style.EMPTY), line) else line
                    guiGraphics.drawString(font, line, x, yOffset, color)
                    yOffset += font.lineHeight
                }
                yOffset += lineSep
            }
        }

        // Rendering the addon / bot
        if (bot == null && addonId != null) {
            val iconRes = rlCustom(addonId!!, "icon.png")
            val icon = Minecraft.getInstance().resourceManager.getResource(iconRes).getOrNull()
            if (icon != null) {
                val pad = 2
                val size = height
                guiGraphics.blit(iconRes, x + pad, y + pad, 0f, 0f, size, size, size, size)
            }
        } else {
            val result = runCatching { renderBot(bot, guiGraphics, width, height, mouseX, mouseY, partialTick) }
            result.onFailure {
                resetRender(guiGraphics)
                Showbiz.log.error("Failed to render bot in preview", it)
            }
            guiGraphics.renderOutline(x - 1, y - 1, width + 2, height + 2, CommonColors.WHITE)
        }

        if (thing.oldScale) {
            val pad = 4
            val text = "This model will be removed or made into a separate addon once we have the whole band remodeled in-scale".literal
            val pose = guiGraphics.pose()
            pose.pushPose()
            pose.translate(0.0, 0.0, depth + 1.0)
            for ((i, line) in font.split(text, width - pad).withIndex()) {
                guiGraphics.drawString(font, line, x + pad, y + pad + (font.lineHeight * i), Color4.WHITE.withOpacity(0.5f).pack())
            }
            pose.popPose()
        }

        // Easter egg :3
        val soundManager = Minecraft.getInstance().soundManager
        val diff = (System.currentTimeMillis() - spinStart).milliseconds
        when {
            // Stopping
            spinStart == 0L && spinSound != null -> run {
                val spinSound = spinSound ?: return
                if (soundManager.isActive(spinSound)) {
                    soundManager.stop(spinSound)
                }
                this.spinSound = null
                return
            }
            // Starting
            diff > spinMeStart && spinStart != 0L && spinSound == null -> {
                val spinSound = SimpleSoundInstance.forUI(ModSounds.YouSpinMe.event, 1.0f, 0.3f)
                soundManager.play(spinSound)
                this.spinSound = spinSound
            }
            // Render
            diff > spinMeStart && spinStart != 0L && spinSound != null -> run {
                val time = diff - spinMeStart
                val (_, text) = spinMeLyrics.entries.firstOrNull { (t, _) -> t > time } ?: return@run
                val wobble = sin(System.currentTimeMillis().toDouble() * 0.014) * 1.5
                guiGraphics.drawCenteredString(font, text, right / 2, bottom - font.lineHeight - 4 + wobble.toInt(), CommonColors.WHITE)
            }
        }
    }

    override fun playDownSound(handler: SoundManager) {
    }

    data class DisplayInfo(val name: String, val description: String, val authors: Collection<String>, val oldScale: Boolean = false) {
        companion object {
            fun from(thing: Any?): DisplayInfo? = when (thing) {
                is AddonBotEntry -> DisplayInfo(
                    name = thing.name,
                    description = thing.description,
                    authors = thing.authors,
                    oldScale = thing.oldScale
                )
                is AddonManifestData -> DisplayInfo(
                    name = thing.name,
                    description = thing.description,
                    authors = thing.authors.toList()
                )
                else -> null
            }
        }
    }

    companion object {
        val spinMeStart = 5.seconds
        val spinMeLyrics: Map<Duration, String> get() {
            val lyrics = mapOf(
                0.seconds to "",
                2.2.seconds to "You spin me right 'round",
                3.8.seconds to "Baby, right 'round",
                4.6.seconds to "Like a record, baby",
                6.7.seconds to "Right 'round, 'round, 'round",
                7.seconds to "",
            )
            return lyrics + lyrics.mapKeys { it.key + lyrics.keys.last() }
        }
    }
}