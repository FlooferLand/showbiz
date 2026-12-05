package com.flooferland.showbiz.screens.widgets

import com.flooferland.showbiz.Showbiz
import com.flooferland.showbiz.Showbiz.MOD_ID
import com.flooferland.showbiz.ShowbizClient
import com.flooferland.showbiz.addons.data.AddonBotEntry
import com.flooferland.showbiz.screens.BotInspectScreen
import com.flooferland.showbiz.types.BitChartStore
import com.flooferland.showbiz.types.IBot
import com.flooferland.showbiz.types.ResourceId
import com.flooferland.showbiz.utils.Extensions.literal
import com.flooferland.showbiz.utils.Extensions.literalParens
import net.minecraft.ChatFormatting
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.ContainerObjectSelectionList
import net.minecraft.client.gui.components.CycleButton
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.client.renderer.Rect2i
import net.minecraft.network.chat.Component
import net.minecraft.util.CommonColors
import kotlin.math.roundToInt

private typealias OnChange = (botId: ResourceId?, variant: String) -> Unit

/** Lists bots mainly for [com.flooferland.showbiz.screens.BotSelectScreen] (or anything that requires a bot selection list) */
class BotListWidget(x: Int, y: Int, width: Int, height: Int) : ContainerObjectSelectionList<BotListWidget.BotEntry>(Minecraft.getInstance(), width, height, y, 18) {
    var visibleCategories = mutableSetOf<String>()
    var onHover: (botId: ResourceId?) -> Unit = {}
    var onChange: OnChange = { _, _ -> }

    var selectedBot: ResourceId? = null
    var selectedVariant: String = IBot.DEFAULT_VARIANT

    val excluded = listOf(
        ResourceId(Showbiz.MOD_ID, "conner"),
        ResourceId(Showbiz.MOD_ID, "singing_clergyman"),
        ResourceId(Showbiz.MOD_ID, "sun"),
        ResourceId(Showbiz.MOD_ID, "moon"),
    )
    var showExcluded = false

    fun isExcluded(botId: ResourceId?): Boolean =
        botId?.let { excluded.contains(it) || it.namespace == "showbiz-dev" } ?: true

    init {
        setPosition(x, y)
    }

    override fun renderListBackground(guiGraphics: GuiGraphics) {
        super.renderListBackground(guiGraphics)
    }

    override fun renderListSeparators(guiGraphics: GuiGraphics) {

    }

    override fun getRowWidth(): Int {
        return (width - 50) - SCROLLBAR_WIDTH
    }

    override fun getScrollbarPosition(): Int {
        return x + width - 5
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, scrollX: Double, scrollY: Double): Boolean {
        scrollAmount -= scrollY * (itemHeight.toDouble() / 2.0) * 2.5
        return true
    }

    public fun setBots(bots: Map<ResourceId, AddonBotEntry>) {
        clearEntries()

        val grouped = bots.entries.sortedBy { it.key.namespace }.groupBy { it.key.namespace }
        selectedBot?.let { visibleCategories += it.namespace }

        // Setting all visible if you have no addons
        if (grouped.keys.all { it == MOD_ID }) visibleCategories = grouped.keys.toMutableSet()

        // Adding the entries
        grouped.forEach { (namespace, botEntries) ->
            if (!showExcluded && namespace == "showbiz-dev" && selectedBot?.namespace != "showbiz-dev") return@forEach

            val category = BotEntry(category = namespace) { _, _ ->
                if (namespace !in visibleCategories) {
                    visibleCategories += namespace
                } else {
                    visibleCategories -= namespace
                }
                setBots(bots)
            }
            addEntry(category)

            if (namespace in visibleCategories) botEntries.sortedBy { it.value.name }.forEach { (botId, bot) ->
                if (!showExcluded && isExcluded(botId) && botId != selectedBot) return@forEach
                val entry = BotEntry(botId, bot) { botId, variant ->
                    selectedBot = botId
                    selectedVariant = variant
                    onChange(botId, variant)
                    setBots(bots)
                }
                addEntry(entry)
            }
        }
    }

    inner class BotEntry(val botId: ResourceId? = null, val bot: AddonBotEntry? = null, val category: String? = null, val click: OnChange) : Entry<BotEntry>() {
        val name = bot?.name
        val nameComp = name?.literalParens() ?: Component.empty()!!

        val viewInsideButton = Button.builder(Component.literal("👁"))
            {
                val minecraft = minecraft ?: return@builder
                val botId = botId ?: return@builder
                minecraft.setScreen(BotInspectScreen(botId, minecraft.screen))
            }
            .tooltip(Tooltip.create("View contents".literal))
            .size(15, 15)
            .build()!!

        val variantButton: CycleButton<String> = CycleButton.builder<String>() { Component.literal(it) }
            .withValues(botId?.let { ShowbizClient.bots[it]?.variants?.keys } ?: setOf(selectedVariant))
            .withInitialValue(selectedVariant)
            .displayOnlyValue()
            .withTooltip { Tooltip.create("Variant".literal) }
            .create(Component.empty()) { _, variant ->
                selectedVariant = variant
                click(selectedBot, selectedVariant)
            }

        val button = Button.builder(nameComp) {
                selectedBot = botId
                selectedVariant = IBot.DEFAULT_VARIANT
                variantButton.value = selectedVariant
                click(selectedBot, selectedVariant)
            }
            .tooltip(Tooltip.create(Component.empty()))
            .build()!!

        override fun render(guiGraphics: GuiGraphics, index: Int, top: Int, left: Int, width: Int, height: Int, mouseX: Int, mouseY: Int, hovering: Boolean, partialTick: Float) {
            val font = Minecraft.getInstance().font

            // Category
            category?.let { category ->
                val pad = 4
                val rect = Rect2i(
                    left,
                    top + (height / 2) - pad,
                    width,
                    font.lineHeight + (pad * 2)
                )
                val open = category in visibleCategories
                val hovered = rect.contains(mouseX, mouseY)
                val bgColor = if (hovered || open) 0xEE444444.toInt() else 0xAA333333.toInt()
                guiGraphics.fill(rect.x, rect.y, rect.x + rect.width, rect.y + rect.height, bgColor)

                val outlineColor = if (hovered) 0xAAFFFFFF.toInt() else 0x88000000.toInt()
                guiGraphics.renderOutline(rect.x, rect.y, rect.width, rect.height, outlineColor)

                val compColor = if (open) ChatFormatting.WHITE else ChatFormatting.GRAY
                val comp = Component.literal(category).withStyle(compColor, ChatFormatting.BOLD)
                guiGraphics.drawCenteredString(font, comp, left + (width / 2), top + (height / 2), 0xfff)
                return
            }

            // Bot / category button
            val selected = selectedBot == botId
            val variants = botId?.let { ShowbizClient.bots[it]?.variants?.keys } ?: setOf(IBot.DEFAULT_VARIANT)
            val showVariant = selected && variants.size > 1
            val variantWidth = if (showVariant) variants.maxOf { font.width(it) + 20 } else 0
            val viewInsideWidth = if (selected) viewInsideButton.width else 0

            var xOffset = left

            if (selected) {
                viewInsideButton.setPosition(xOffset, top)
                viewInsideButton.setSize(itemHeight, itemHeight)
                xOffset += viewInsideButton.width
            }

            button.setPosition(xOffset, top)
            button.setSize(width - variantWidth - viewInsideWidth, itemHeight)
            button.tooltip = Tooltip.create(
                Component.literal("${botId?.namespace}:").withStyle(ChatFormatting.GRAY)
                    .append(Component.literal("${botId?.path}").withStyle(ChatFormatting.WHITE))
            )
            button.message = (if (selected) Component.literal(name ?: "").withStyle(ChatFormatting.GRAY) else nameComp.copy())
                .let {
                    if (isExcluded(botId)) it.append(
                        Component.literal(" (hidden)").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC)
                    ) else it
                }
            xOffset += button.width

            if (showVariant) {
                variantButton.setPosition(xOffset, top)
                variantButton.setSize(variantWidth, itemHeight)
            } else if (variants.size > 1) {
                val text = Component.literal("+${variants.size - 1}")
                val textWidth = font.width(text)
                guiGraphics.drawString(font, text, xOffset - textWidth - 4, top + (button.height / 2) - (font.lineHeight / 2), CommonColors.WHITE)
            }
            button.active = !selected

            if (bot != null && botId != null) {
                button.render(guiGraphics, mouseX, mouseY, partialTick)
                if (selected) viewInsideButton.render(guiGraphics, mouseX, mouseY, partialTick)
                if (showVariant) variantButton.render(guiGraphics, mouseX, mouseY, partialTick)
                if (button.isHoveredOrFocused) onHover(botId)
            }

            // Bot supported formats
            runCatching {
                if (bot == null) return@runCatching

                val supported = Component.empty()
                if (bot.accepts.rockafire) supported.append(Component.literal("r").withColor(Showbiz.charts.getColorId(BitChartStore.RAE_ID)))
                if (bot.accepts.fnaf1) supported.append(Component.literal("f").withColor(Showbiz.charts.getColorId(BitChartStore.FAZ_ID)))

                val (w, h) = Pair(font.width(supported), font.lineHeight / 2)
                val (x, y) = Pair(left - 15, button.y + (button.height * 0.25).roundToInt())
                if ((mouseX > x - w && mouseX < x + w) && (mouseY > y - w && mouseY < y + h)) {
                    guiGraphics.renderTooltip(font, Component.literal("Supported formats"), mouseX, mouseY)
                }
                guiGraphics.drawCenteredString(font, supported, x, y, 0xfff)
            }
        }

        override fun mouseClicked(mouseX: Double, mouseY: Double, button: Int): Boolean {
            if (category != null) {
                click(selectedBot, selectedVariant)
                return true
            }
            return listOf(this.button, this.viewInsideButton, this.variantButton).any { it.mouseClicked(mouseX, mouseY, button) }
        }

        override fun children() = if (selectedBot == botId) listOf(button, variantButton) else listOf(button)
        override fun narratables() = if (selectedBot == botId) listOf(button, variantButton) else listOf(button)

        override fun setFocused(focused: Boolean) { button.isFocused = focused }
        override fun isFocused() = button.isFocused
    }
}