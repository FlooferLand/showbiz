package com.flooferland.showbiz.screens.widgets

import com.flooferland.showbiz.addons.AddonNotice
import com.flooferland.showbiz.addons.AddonNotices
import com.flooferland.showbiz.screens.widgets.base.BaseContainerWidget
import com.flooferland.showbiz.utils.Extensions.darkGray
import com.flooferland.showbiz.utils.Extensions.gray
import com.flooferland.showbiz.utils.Extensions.lighterGray
import com.flooferland.showbiz.utils.Extensions.literal
import com.flooferland.showbiz.utils.Extensions.plus
import com.flooferland.showbiz.utils.Extensions.plusAssign
import com.flooferland.showbiz.utils.Extensions.red
import com.flooferland.showbiz.utils.Extensions.yellow
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.ObjectSelectionList
import net.minecraft.network.chat.Component
import net.minecraft.util.CommonColors
import net.minecraft.util.FormattedCharSequence

class TextViewWidget(x: Int = 0, y: Int = 0, width: Int, height: Int, val itemHeight: Int = 20) : BaseContainerWidget(x, y, width, height) {
    val minecraft get() = Minecraft.getInstance()!!
    val font get() = minecraft.font!!

    data class Line(val id: String, val badge: Component)

    private var lines = mutableListOf<Line>()

    lateinit private var tabList: SelectionList
    lateinit private var textList: SelectionList

    var wrapWidth = 0

    init { refresh() }

    fun refresh() {
        clearWidgets()

        val listTop = 32
        val listHeight = height - 60

        val nameWidthMax = lines.maxOfOrNull { font.width(it.id) } ?: 0
        val badgeWidthMax = lines.maxOfOrNull { font.width(it.badge) } ?: 0
        val addonWidth = nameWidthMax + badgeWidthMax + 25
        val noticeX = addonWidth + 20
        val noticeWidth = width - noticeX - 10
        wrapWidth = noticeWidth - 30

        // Addon name list
        tabList = SelectionList(minecraft, addonWidth, listHeight, listTop, font.lineHeight + 5)
        tabList.place(10, listTop, addonWidth, listHeight)
        for (line in lines) {
            val row = TabWidget(line.id, line.badge) { setTab(line.id) }
            tabList.addRow(row)
            if (line.id == lines.firstOrNull()?.id) tabList.selected = row
        }
        addWidget(tabList)

        // Notice list
        textList = SelectionList(minecraft, noticeWidth, listHeight, listTop, font.lineHeight + 2)
        textList.place(noticeX, listTop, noticeWidth, listHeight)
        addWidget(textList)

        // addonIds.firstOrNull()?.let { setTab(it) }
    }

    fun addLine(id: String, badge: Component) {
        lines += Line(id, badge)
    }

    fun setTab(id: String) {
        textList.clearRows()
        textList.scrollAmount = 0.0
        for ((i, notice) in AddonNotices.getAddon(id).withIndex()) {
            val backgroundColor = if (i % 2 == 0) 0x66000000 else 0x66404040
            val labelText = when (notice.severity) {
                AddonNotice.Severity.Info -> "Info".literal.lighterGray
                AddonNotice.Severity.Warning -> "Warning".literal.yellow
                AddonNotice.Severity.Error -> "Error".literal.red
            }
            val side = when (notice.side) {
                AddonNotice.Side.Assets -> "resource pack"
                AddonNotice.Side.Data -> "data pack"
            }.let { " - $it".literal.darkGray }

            val label = labelText + side
            notice.title?.let { label += " : $it".literal.gray }

            val text = notice.text.copy()
            notice.throwable?.let { throwable ->
                val message = throwable.localizedMessage ?: throwable.message ?: ""
                val trace = throwable.stackTrace.take(5).joinToString("\n") { "\tat $it" }
                val body = if ('\n' in message || ':' in message) message else "$message\n$trace".trim()
                val errorText = "${throwable.javaClass.simpleName}: $body"
                text += "\n${errorText}\n".literal.red
            }

            // Adding lines
            textList.addRow(LineWidget(label.visualOrderText, backgroundColor, 4, true, text))
            font.split(text, wrapWidth).forEach { line ->
                textList.addRow(LineWidget(line, backgroundColor, 12, false, text))
            }
            textList.addRow(LineWidget(FormattedCharSequence.EMPTY, backgroundColor, 0, false, text))
        }
    }

    private class SelectionList(minecraft: Minecraft, width: Int, height: Int, y: Int, itemHeight: Int) : ObjectSelectionList<EntryWidget>(minecraft, width, height, y, itemHeight) {
        override fun getRowWidth() = width - 8
        override fun getRowLeft() = x + 5
        override fun getScrollbarPosition() = x + width - 6

        fun place(x: Int, y: Int, width: Int, height: Int) {
            updateSizeAndPosition(width, height, y)
            this.x = x
        }

        fun addRow(line: EntryWidget) = addEntry(line)
        fun clearRows() = clearEntries()
    }

    private abstract class EntryWidget : ObjectSelectionList.Entry<EntryWidget>() {
        override fun mouseClicked(mouseX: Double, mouseY: Double, button: Int): Boolean = false
    }

    private inner class TabWidget(val text: String, val badgeText: Component? = null, val onSelect: () -> Unit) : EntryWidget() {
        override fun getNarration() = Component.literal(text)!!
        override fun render(graphics: GuiGraphics, index: Int, top: Int, left: Int, width: Int, height: Int, mouseX: Int, mouseY: Int, hovering: Boolean, partialTick: Float) {
            if (!visible || !active) return

            val y = top + (height - font.lineHeight) / 2
            val text = Component.literal(text)

            val color = if (hovering) 0xFFFFA0 else CommonColors.WHITE
            graphics.drawString(font, text, left + 4, y, color, false)
            if (badgeText != null) {
                graphics.drawString(font, badgeText, left + width - font.width(badgeText) - 8, y, color, false)
            }
        }
        override fun mouseClicked(mouseX: Double, mouseY: Double, button: Int): Boolean {
            onSelect()
            return true
        }
    }

    private inner class LineWidget(val line: FormattedCharSequence, val backgroundColor: Int, val indent: Int, val topBorder: Boolean, val text: Component) : EntryWidget() {
        override fun getNarration() = text
        override fun render(graphics: GuiGraphics, index: Int, top: Int, left: Int, width: Int, height: Int, mouseX: Int, mouseY: Int, hovering: Boolean, partialTick: Float) {
            if (!visible || !active) return

            val fillTop = top - 4
            graphics.fill(left, fillTop, left + width, top + height, backgroundColor)
            if (topBorder) graphics.fill(left, fillTop, left + width, fillTop + 1, 0x66FFFFFF)
            graphics.drawString(font, line, left + indent, top + (height - font.lineHeight) / 2, CommonColors.WHITE, false)
        }
    }
}