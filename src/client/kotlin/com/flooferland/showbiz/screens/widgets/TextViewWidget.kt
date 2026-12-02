package com.flooferland.showbiz.screens.widgets

import com.flooferland.showbiz.screens.widgets.base.BaseContainerWidget
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.ObjectSelectionList
import net.minecraft.network.chat.Component
import net.minecraft.util.CommonColors
import net.minecraft.util.FormattedCharSequence

class TextViewWidget(x: Int = 0, y: Int = 0, width: Int, height: Int, val itemHeight: Int = 20) : BaseContainerWidget(x, y, width, height) {
    val minecraft get() = Minecraft.getInstance()!!
    val font get() = minecraft.font!!

    data class Line(val header: Component, val content: Component)
    data class Tab(val name: Component, val badge: Component?, val lines: Collection<Line>)

    private var tabs = mutableListOf<Tab>()

    lateinit private var tabList: SelectionList
    lateinit private var contentList: SelectionList

    var wrapWidth = 0

    init { refresh() }

    fun refresh() {
        clearWidgets()

        val listTop = 32
        val listHeight = height - 60

        val nameWidthMax = tabs.maxOfOrNull { tab -> font.width(tab.name) } ?: 0
        val badgeWidthMax = tabs.maxOfOrNull { tab -> tab.badge?.let { font.width(it) } ?: 0 } ?: 0
        val totalWidth = nameWidthMax + badgeWidthMax + 25
        val noticeX = totalWidth + 20
        val noticeWidth = width - noticeX - 10
        wrapWidth = noticeWidth - 30

        // Tab list
        tabList = SelectionList(minecraft, totalWidth, listHeight, listTop, font.lineHeight + 5)
        tabList.place(10, listTop, totalWidth, listHeight)
        for (tab in tabs) {
            val row = TabWidget(tab.name, tab.badge) { setTab(tab) }
            tabList.addRow(row)
            if (tab.name == tabs.firstOrNull()?.name) tabList.selected = row
        }
        addWidget(tabList)

        // Content list
        contentList = SelectionList(minecraft, noticeWidth, listHeight, listTop, font.lineHeight + 2)
        contentList.place(noticeX, listTop, noticeWidth, listHeight)
        addWidget(contentList)

        tabs.firstOrNull()?.let { setTab(it) }
    }

    fun addTab(id: Component, badge: Component?, lines: Collection<Line>) {
        tabs += Tab(id, badge, lines)
    }

    fun setTab(tab: Tab) {
        contentList.clearRows()
        contentList.scrollAmount = 0.0
        for ((i, entry) in tab.lines.withIndex()) {
            val backgroundColor = if (i % 2 == 0) 0x66000000 else 0x66404040

            // Adding lines
            contentList.addRow(LineWidget(entry.header.visualOrderText, backgroundColor, 4, true, entry.content))
            font.split(entry.content, wrapWidth).forEach { line ->
                contentList.addRow(LineWidget(line, backgroundColor, 12, false, entry.content))
            }
            contentList.addRow(LineWidget(FormattedCharSequence.EMPTY, backgroundColor, 0, false, entry.content))
        }
    }

    private class SelectionList(minecraft: Minecraft, width: Int, height: Int, y: Int, itemHeight: Int) : ObjectSelectionList<EntryWidget>(minecraft, width, height, y, itemHeight) {
        override fun getRowWidth() = width - 8
        override fun getRowLeft() = x + 5
        override fun getScrollbarPosition() = x + width - 6

        override fun mouseScrolled(mouseX: Double, mouseY: Double, scrollX: Double, scrollY: Double): Boolean {
            val speed = 5.0
            scrollAmount -= scrollY * (itemHeight.toDouble() / 2.0) * speed
            return true
        }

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

    private inner class TabWidget(val text: Component, val badgeText: Component? = null, val onSelect: () -> Unit) : EntryWidget() {
        override fun getNarration() = text
        override fun render(graphics: GuiGraphics, index: Int, top: Int, left: Int, width: Int, height: Int, mouseX: Int, mouseY: Int, hovering: Boolean, partialTick: Float) {
            if (!visible || !active) return

            val y = top + (height - font.lineHeight) / 2
            val text = text.copy()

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
            graphics.drawString(font, line, left + indent, top + (height - font.lineHeight) / 2, CommonColors.WHITE, true)
        }
    }
}