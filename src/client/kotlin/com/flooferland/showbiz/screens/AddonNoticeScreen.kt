package com.flooferland.showbiz.screens

import com.flooferland.showbiz.addons.AddonNotice
import com.flooferland.showbiz.addons.AddonNotices
import com.flooferland.showbiz.screens.widgets.TextViewWidget
import com.flooferland.showbiz.utils.Extensions.literal
import com.flooferland.showbiz.utils.Extensions.plus
import com.flooferland.showbiz.utils.Extensions.red
import com.flooferland.showbiz.utils.Extensions.yellow
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import net.minecraft.util.CommonColors

class AddonNoticeScreen(val parent: Screen? = null) : Screen(Component.literal("Showbiz Addon Notice")) {
    lateinit var viewWidget: TextViewWidget

    override fun init() {
        val addonIds = AddonNotices.getAddonIds().toList()

        viewWidget = TextViewWidget(0, 0, width, height)
        addRenderableWidget(viewWidget)

        for (id in addonIds) {
            val notices = AddonNotices.getAddon(id)
            val errors = notices.count { it.severity == AddonNotice.Severity.Error }
            val warnings = notices.count { it.severity == AddonNotice.Severity.Warning }
            viewWidget.addLine(id, makeBadge(errors, warnings))
        }
        viewWidget.refresh()

        // Close button
        addRenderableWidget(
            Button.builder(CommonComponents.GUI_ACKNOWLEDGE) { onClose() }
                .bounds(width / 2 - 100, height - 25, 200, 20)
                .build()
        )
    }

    override fun onClose() {
        minecraft?.setScreen(parent)
    }

    fun makeBadge(errors: Int, warnings: Int): Component =
        Component.empty() + "$errors E".literal.red + " " + "$warnings W".literal.yellow

    override fun render(guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        super.render(guiGraphics, mouseX, mouseY, partialTick)
        guiGraphics.drawCenteredString(font, title, width / 2, 12, CommonColors.WHITE)
    }
}