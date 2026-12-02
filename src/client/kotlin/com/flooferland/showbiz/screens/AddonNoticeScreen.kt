package com.flooferland.showbiz.screens

import com.flooferland.showbiz.addons.AddonNotice
import com.flooferland.showbiz.addons.AddonNotices
import com.flooferland.showbiz.screens.widgets.TextViewWidget
import com.flooferland.showbiz.utils.Extensions.darkGray
import com.flooferland.showbiz.utils.Extensions.gray
import com.flooferland.showbiz.utils.Extensions.lighterGray
import com.flooferland.showbiz.utils.Extensions.literal
import com.flooferland.showbiz.utils.Extensions.plus
import com.flooferland.showbiz.utils.Extensions.plusAssign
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
            val lines = notices.map { notice ->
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
                TextViewWidget.Line(
                    header = label,
                    content = text
                )
            }
            viewWidget.addTab(id.literal, makeBadge(errors, warnings), lines)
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
        if (parent != null) minecraft?.setScreen(parent)
        else super.onClose()
    }

    fun makeBadge(errors: Int, warnings: Int): Component =
        Component.empty() + "$errors E".literal.red + " " + "$warnings W".literal.yellow

    override fun render(guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        super.render(guiGraphics, mouseX, mouseY, partialTick)
        guiGraphics.drawCenteredString(font, title, width / 2, 12, CommonColors.WHITE)
    }
}