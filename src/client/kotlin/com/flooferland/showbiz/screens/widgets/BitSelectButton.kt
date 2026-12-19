package com.flooferland.showbiz.screens.widgets

import com.flooferland.bizlib.ChartId
import com.flooferland.bizlib.bits.BitChartStore
import com.flooferland.bizlib.bits.BitUtils
import com.flooferland.showbiz.Showbiz
import com.flooferland.showbiz.registry.ModClientSprites
import com.flooferland.showbiz.screens.widgets.base.BaseContainerWidget
import com.flooferland.showbiz.show.BitId
import com.flooferland.showbiz.show.toBitId
import com.flooferland.showbiz.types.MappedBits
import com.flooferland.showbiz.utils.Extensions.gray
import com.flooferland.showbiz.utils.Extensions.green
import com.flooferland.showbiz.utils.Extensions.literal
import com.flooferland.showbiz.utils.Extensions.plus
import com.flooferland.showbiz.utils.Extensions.plusAssign
import com.mojang.blaze3d.systems.RenderSystem
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.*
import net.minecraft.client.gui.narration.NarratedElementType
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import kotlin.math.max

private typealias MoveSet = MutableSet<String>

class BitSelectButton(x: Int, y: Int, width: Int, height: Int = 15) :
    AbstractButton(x, y, width, height, Component.empty()) {

    constructor(width: Int, height: Int) : this(0, 0, width, height)

    private val chartIds = (Showbiz.charts.ids + "any").distinct()
    private val rowHeight = 13

    val popupY get() = y + height
    val popupHeight get() = max(0, Minecraft.getInstance().screen!!.height - popupY - 5)
    val popupWidth get() = max(180, width + 1)

    private val contentY get() = popupY + rowHeight * 2 + 4
    private val contentHeight get() = max(0, popupHeight - (contentY - popupY))
    private val font get() = Minecraft.getInstance().font

    var values = MappedBits()
    var onChanged: ((MappedBits) -> Unit)? = null

    var expanded = false
        private set
    var pickingChart: String? = null
        private set

    class ChartButtonEntry(val button: Button, val variants: Map<String, Button>) : BaseContainerWidget(0, 0, 20, 10) {
        init {
            addWidget(button)
            variants.values.forEach { addWidget(it) }
        }
        override fun updatePosition() {
            super.updatePosition()

            val pad = 5
            val variantWidth = variants.values.sumOf { font.width(it.message) + (pad * 2) }
            var xOffset = x
            button.x = x
            button.y = y
            button.width = width - variantWidth
            button.height = height
            xOffset += button.width
            for ((variant, button) in variants) {
                button.x = xOffset
                button.y = y
                button.width = font.width(button.message) + (pad * 2)
                button.height = height
                xOffset += button.width
            }
        }
    }

    private var choosingChart = true
    private var scrollOffset = 0.0
    private var chartButtons = mutableMapOf<ChartId, ChartButtonEntry>()
    private var bitEntries = mutableListOf<AbstractWidget>()
    private var searchBar: EditBox? = null
    private var labelScrollStartMs = 0L

    private val chartPickerButton = Button.builder("Choose a chart".literal) {
        if (!choosingChart) showChartPicker()
    }.size(0, rowHeight).build()

    fun popupSetOpen(open: Boolean) {
        if (!open) {
            expanded = false
            pickingChart = null
            searchBar = null
            chartButtons.clear()
            bitEntries.clear()
            if (activeButton == this) activeButton = null
            return
        }

        if (activeButton != this) activeButton?.popupSetOpen(false)

        activeButton = this
        expanded = true
        choosingChart = true
        pickingChart = null
        scrollOffset = 0.0
        labelScrollStartMs = System.currentTimeMillis()

        searchBar = EditBox(
            Minecraft.getInstance().font,
            popupWidth - 10,
            rowHeight,
            "Search".literal
        ).apply {
            setPosition(x + 5, popupY + rowHeight + 2)
            tooltip = Tooltip.create("Search".literal)
            isFocused = true
            setResponder(::filterEntries)
        }

        rebuildChartButtons()
        positionPopupControls()
    }

    private fun showChartPicker() {
        choosingChart = true
        pickingChart = null
        scrollOffset = 0.0
        searchBar?.value = ""
        rebuildChartButtons()
        positionPopupControls()
    }

    private fun openChart(chartId: String, variant: String? = null) {
        choosingChart = false
        pickingChart = chartId
        scrollOffset = 0.0
        searchBar?.value = ""
        rebuildBitEntries(chartId, variant)
        positionPopupControls()
    }

    private fun rebuildChartButtons() {
        chartButtons.clear()
        for (chartId in chartIds) {
            val chart = BitChartStore.get(chartId) ?: continue
            val selectedCount = values.getOrPutDefault(chartId).size

            // Main chart button
            val button = Button.builder("$chartId ($selectedCount)".literal)
                { openChart(chartId) }
                .build()

            // Chart variant buttons
            val variants = mutableMapOf<String, Button>()
            for (variant in chart.variants.keys) {
                val button = Button.builder(variant.literal)
                    { openChart(chartId, variant) }
                    .build()
                variants[variant] = button
            }

            chartButtons[chartId] = ChartButtonEntry(button, variants)
        }
        filterEntries(searchBar?.value.orEmpty())
    }

    private fun rebuildBitEntries(chartId: String, variant: String? = null) {
        val chart = BitChartStore.get(chartId)?.let { chart -> variant?.let { chart.variants[it] } ?: chart } ?: return
        val selection = values.getOrPutDefault(chartId)
        val usedBits = chart.bits.keys
        val entries = mutableListOf<AbstractWidget>()

        fun addHeader(text: String) {
            entries.add(StringWidget(x + 5, 0, popupWidth - 10, rowHeight, Component.literal(text), font))
        }

        fun addBitEntry(fixture: String, movement: String, bitId: BitId, selected: Boolean) {
            entries.add(
                BitEntryButton(x + 5, 0, popupWidth - 10, rowHeight, fixture, movement, bitId, selected) {
                    when {
                        selected -> {
                            values.removeBit(chartId, bitId)
                            onChanged?.invoke(values)
                            rebuildBitEntries(chartId)
                        }

                        Screen.hasShiftDown() -> {
                            if (bitId in selection) values.removeBit(chartId, bitId)
                            else values.addBit(chartId, bitId)

                            onChanged?.invoke(values)
                            rebuildBitEntries(chartId)
                        }

                        else -> {
                            values.clearBits(chartId)
                            values.addBit(chartId, bitId)
                            onChanged?.invoke(values)
                            popupSetOpen(false)
                        }
                    }
                }
            )
        }

        if (selection.isNotEmpty()) {
            addHeader("Selected")

            selection.forEach { bitId ->
                val bit = chart.bits[bitId]
                val fixture = bit?.fixture ?: "Unknown fixture"
                val movement = bit?.movements?.firstOrNull() ?: "Bit $bitId"

                addBitEntry(fixture, movement, bitId, selected = true)
            }
        }

        var lastFixture: String? = null
        for ((bitId, entry) in chart.bits) {
            val (fixture, movements) = entry
            if (lastFixture != fixture) {
                addHeader(fixture)
                lastFixture = fixture
            }
            movements
                .filter { bitId !in selection }
                .sortedBy { it }
                .forEach { movement ->
                    addBitEntry(fixture, movement, bitId, selected = false)
                }
        }

        addHeader("unused")
        for (i in 1..BitUtils.DRAWER_MAX.toInt()) {
            val bitId = i.toBitId()
            if (bitId in usedBits) continue
            addBitEntry("unused", "Bit $bitId", bitId, selected = false)
        }

        bitEntries = entries
        filterEntries(searchBar?.value.orEmpty())
    }

    private fun filterEntries(text: String) {
        val query = text.lowercase().trim()

        if (choosingChart) {
            chartButtons.forEach { (chartId, entry) ->
                val visible = query.isEmpty() || query in chartId.lowercase()
                entry.button.visible = visible
                entry.variants.values.forEach { it.visible = visible }
            }
        } else {
            var currentHeader: StringWidget? = null
            var headerMatches = false

            bitEntries.forEach { widget ->
                when (widget) {
                    is StringWidget -> {
                        currentHeader = widget
                        val header = widget.message.string.lowercase()
                            .replace('_', ' ')

                        headerMatches = query.isEmpty() || query in header
                        widget.visible = headerMatches
                    }

                    is BitEntryButton -> {
                        val entryMatches = query.isEmpty() || query in widget.searchKey
                        widget.visible = headerMatches || entryMatches
                        if (entryMatches) currentHeader?.visible = true
                    }

                    else -> widget.visible = query.isEmpty()
                }
            }
        }

        updateListScroll(0.0)
    }

    private fun mappingLabel(chartId: String, bitId: BitId, showName: Boolean = false): Component {
        val label = "$chartId:$bitId".literal
        if (showName) {
            val chart = BitChartStore.get(chartId)
            val move = chart?.bits?.get(bitId)
            if (move != null)
                label += " (${move.fixture}.${move.movements.firstOrNull()})".literal.gray
        }
        return label
    }

    private fun selectedMappingLabels(showName: Boolean = false): List<Component> {
        val all = (chartIds + values.entries.map { it.key }).distinct()
        return all.flatMap { chartId ->
            values.getOrPutDefault(chartId).map { bitId -> mappingLabel(chartId, bitId, showName) }
        }
    }

    private fun renderHoveredItemTooltip(guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int) {
        val font = Minecraft.getInstance().font

        if (choosingChart) {
            val (chartId, entry) = chartButtons.entries.firstOrNull() { it.value.visible && it.value.isMouseOver(mouseX.toDouble(), mouseY.toDouble()) } ?: return
            val selected = values.getOrPutDefault(chartId)
            val tooltipLines = listOf("$chartId mappings".literal) + selected.map { bitId -> mappingLabel(chartId, bitId, showName = true) }
            guiGraphics.renderTooltip(font, tooltipLines.map { it.visualOrderText }, mouseX, mouseY)
            return
        }

        val hoveredEntry = bitEntries.filterIsInstance<BitEntryButton>().firstOrNull {
            it.visible && it.isMouseOver(mouseX.toDouble(), mouseY.toDouble())
        } ?: return

        guiGraphics.renderTooltip(font, hoveredEntry.tooltipLines.map { it.visualOrderText }, mouseX, mouseY)
    }

    override fun onPress() {
        popupSetOpen(!expanded)
    }

    override fun renderWidget(guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        super.renderWidget(guiGraphics, mouseX, mouseY, partialTick)

        val labels = selectedMappingLabels()
        val text = if (labels.isEmpty()) "No mappings" else labels.joinToString(", ") { it.string }
        val font = Minecraft.getInstance().font
        val textX = x + 5
        val textY = y + (height - font.lineHeight) / 2
        val availableWidth = width - 10
        val textWidth = font.width(text)

        guiGraphics.enableScissor(textX, y, x + width - 5, y + height)

        if (textWidth <= availableWidth) {
            guiGraphics.drawString(font, text, textX, textY, 0xFFFFFFFF.toInt())
        } else if (availableWidth > 0) {
            val cycleWidth = textWidth + 16
            val offset = ((System.currentTimeMillis() - labelScrollStartMs) / 35 % cycleWidth).toInt()
            guiGraphics.drawString(font, text, textX - offset, textY, 0xFFFFFFFF.toInt())
            guiGraphics.drawString(font, text, textX - offset + cycleWidth, textY, 0xFFFFFFFF.toInt())
        }

        guiGraphics.disableScissor()

        if (!expanded) {
            if (isHovered) {
                val tooltipLines = selectedMappingLabels(showName = true)
                if (tooltipLines.isNotEmpty()) {
                    guiGraphics.renderTooltip(font, tooltipLines.map { it.visualOrderText }, mouseX, mouseY)
                }
            }
            return
        }

        guiGraphics.pose().pushPose()
        guiGraphics.pose().translate(0f, 0f, 5f)
        guiGraphics.fill(x, popupY, x + popupWidth, popupY + popupHeight, 0x99000000.toInt())

        chartPickerButton.x = x + 5
        chartPickerButton.y = popupY + 1
        chartPickerButton.width = popupWidth - 10
        chartPickerButton.message = Component.literal(if (choosingChart) "Choose a chart" else "< Choose a chart")
        chartPickerButton.active = !choosingChart
        chartPickerButton.render(guiGraphics, mouseX, mouseY, partialTick)

        searchBar?.render(guiGraphics, mouseX, mouseY, partialTick)

        guiGraphics.enableScissor(x, contentY, x + popupWidth, contentY + contentHeight)

        // Drawing the buttons
        val widgets = if (choosingChart) chartButtons.values else bitEntries
        val firstVisibleY = contentY - rowHeight
        val lastVisibleY = contentY + contentHeight
        widgets.forEach { widget ->
            if (widget.visible && widget.y in firstVisibleY..lastVisibleY) {
                widget.render(guiGraphics, mouseX, mouseY, partialTick)
            }
        }
        if (widgets.none { it.visible }) {
            guiGraphics.drawString(font, "No matches", x + 5, contentY + 2, 0xFFFFFFFF.toInt())
        }

        guiGraphics.disableScissor()
        guiGraphics.renderOutline(x - 1, popupY - 1, popupWidth + 1, popupHeight + 1, 0xFFFFFFFF.toInt())
        renderHoveredItemTooltip(guiGraphics, mouseX, mouseY)
        guiGraphics.pose().popPose()
    }

    override fun keyPressed(keyCode: Int, scanCode: Int, modifiers: Int): Boolean {
        if (expanded && searchBar?.isFocused == true) {
            return searchBar?.keyPressed(keyCode, scanCode, modifiers) == true
        }
        return super.keyPressed(keyCode, scanCode, modifiers)
    }

    override fun charTyped(codePoint: Char, modifiers: Int): Boolean {
        if (expanded && searchBar?.isFocused == true) {
            return searchBar?.charTyped(codePoint, modifiers) == true
        }
        return super.charTyped(codePoint, modifiers)
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, scrollX: Double, scrollY: Double): Boolean {
        if (!isMouseOverPopup(mouseX, mouseY)) return false
        updateListScroll(scrollOffset - scrollY * rowHeight)
        return true
    }

    override fun mouseClicked(mouseX: Double, mouseY: Double, button: Int): Boolean {
        if (!active || !visible) return false

        if (isMouseOverPopup(mouseX, mouseY)) {
            when {
                mouseY < popupY + rowHeight + 2 ->
                    chartPickerButton.mouseClicked(mouseX, mouseY, button)

                mouseY < contentY -> {
                    searchBar?.isFocused = true
                    searchBar?.mouseClicked(mouseX, mouseY, button)
                    searchBar?.onClick(mouseX, mouseY)
                }

                else -> {
                    val widgets = if (choosingChart) chartButtons.values else bitEntries
                    widgets
                        .filter { it.visible }
                        .forEach { it.mouseClicked(mouseX, mouseY, button) }
                }
            }
            return true
        }

        if (expanded && !super.isMouseOver(mouseX, mouseY)) {
            popupSetOpen(false)
            return true
        }

        return super.mouseClicked(mouseX, mouseY, button)
    }

    override fun isMouseOver(mouseX: Double, mouseY: Double): Boolean =
        super.isMouseOver(mouseX, mouseY) || isMouseOverPopup(mouseX, mouseY)

    private fun isMouseOverPopup(mouseX: Double, mouseY: Double): Boolean =
        expanded &&
                mouseX > x && mouseX < x + popupWidth &&
                mouseY > popupY && mouseY < popupY + popupHeight

    private fun updateListScroll(scroll: Double = scrollOffset) {
        val widgets = if (choosingChart) chartButtons.values else bitEntries
        val maxScroll = max(0.0, widgets.count { it.visible } * rowHeight.toDouble() - contentHeight)
        scrollOffset = scroll.coerceIn(0.0, maxScroll)

        var visibleIndex = 0
        widgets.forEach { widget ->
            if (widget.visible) {
                widget.x = x + 5
                widget.y = contentY + visibleIndex * rowHeight - scrollOffset.toInt()
                widget.width = popupWidth - 10
                widget.height = rowHeight
                visibleIndex++
            }
        }
    }

    private fun positionPopupControls() {
        chartPickerButton.x = x + 5
        chartPickerButton.y = popupY + 1
        chartPickerButton.width = popupWidth - 10
        searchBar?.setPosition(x + 5, popupY + rowHeight + 2)
        updateListScroll(0.0)
    }

    override fun setX(x: Int) {
        super.setX(x)
        positionPopupControls()
    }

    override fun setY(y: Int) {
        super.setY(y)
        positionPopupControls()
    }

    override fun updateWidgetNarration(narration: NarrationElementOutput) {
        narration.add(NarratedElementType.HINT, "Bit mappings")
    }

    inner class BitEntryButton(
        x: Int,
        y: Int,
        width: Int,
        height: Int,
        fixtureName: String,
        movementName: String,
        bitId: BitId,
        private val selectionButton: Boolean,
        private val pressed: () -> Unit
    ) : AbstractButton(x, y, width, height, Component.empty()) {
        val searchKey = "$bitId $movementName $fixtureName".lowercase()
            .replace('_', ' ')

        val tooltipLines = listOf(
            "$fixtureName.$movementName".literal,
            "Bit $bitId".literal.gray,
            (if (selectionButton) "Click to deselect" else "Hold shift to multi-select").literal.gray
        )

        init {
            message = bitId.toString().literal.green + " ".literal + movementName.literal
        }

        override fun onPress() = pressed()

        override fun renderWidget(guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
            val font = Minecraft.getInstance().font

            guiGraphics.setColor(0.4f, 0.4f, 0.4f, alpha)
            RenderSystem.enableBlend()
            RenderSystem.enableDepthTest()
            guiGraphics.blitSprite(ModClientSprites.button.get(active, isHoveredOrFocused()), x, y, width, height)
            guiGraphics.setColor(1f, 1f, 1f, 1f)
            guiGraphics.drawString(font, message, x + 4, y + 1 + (height - font.lineHeight) / 2, 0xFFFFFFFF.toInt())

            if (selectionButton) {
                guiGraphics.drawString(
                    font,
                    "x",
                    x + width - font.width("x") - 5,
                    y + (height - font.lineHeight) / 2,
                    0xFFFF2222.toInt()
                )
            }
        }

        override fun updateWidgetNarration(narrationElementOutput: NarrationElementOutput) {
            narrationElementOutput.add(NarratedElementType.HINT, message)
        }
    }

    companion object {
        var activeButton: BitSelectButton? = null
    }
}