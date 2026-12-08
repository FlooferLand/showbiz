package com.flooferland.showbiz.screens

import com.flooferland.showbiz.ClientPackets
import com.flooferland.showbiz.addons.data.AddonBotEntry
import com.flooferland.showbiz.menus.BotSelectMenu
import com.flooferland.showbiz.network.packets.BotListPacket
import com.flooferland.showbiz.network.packets.BotListSelectPacket
import com.flooferland.showbiz.screens.widgets.BotListWidget
import com.flooferland.showbiz.screens.widgets.BotPreviewWidget
import com.flooferland.showbiz.types.ResourceId
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking
import net.minecraft.ChatFormatting
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.components.StringWidget
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.inventory.MenuAccess
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.player.Inventory
import org.lwjgl.glfw.GLFW

class BotSelectScreen(val selectMenu: BotSelectMenu, inventory: Inventory, title: Component) : Screen(title), MenuAccess<BotSelectMenu> {
    var bots = mutableMapOf<ResourceId, AddonBotEntry>()
    var loading = true

    override fun getMenu() = selectMenu
    override fun isPauseScreen() = false

    var selectedBot = menu.data.botId
    var selectedVariant = menu.data.botVariant
    var searchText: String = ""

    override fun init() {
        ClientPlayNetworking.send(BotListPacket())
        refresh()
    }

    fun clean(text: String) =
        text.lowercase().replace("the ", "").trim()

    fun botFilter(bot: Map.Entry<ResourceId, AddonBotEntry>) =
        clean(bot.value.name).contains(clean(searchText), ignoreCase = true)
            || bot.key == selectedBot

    fun updatePreview(preview: BotPreviewWidget) {
        val botInfo = preview.botId?.let { bots[it] }
        if (botInfo != null) {
            val nameHeight = font.wordWrapHeight(botInfo.name, preview.width)
            val descriptionHeight = font.wordWrapHeight(botInfo.description, preview.width)
            val authorsHeight = botInfo.authors.sumOf { font.wordWrapHeight(it, preview.width) }

            val previewHeight = nameHeight + descriptionHeight + authorsHeight + (font.lineHeight * 4)
            preview.height = ((height * 0.8).toInt() - previewHeight).coerceAtLeast(40)
        } else {
            preview.height = (height * 0.1).toInt()
        }
        preview.reset()
    }

    fun refresh() {
        clearWidgets()
        val searchBarHeight = 15
        val maxWidth = (width * 0.98).toInt()
        val maxHeight = (height * 0.93).toInt() - searchBarHeight

        // Bot preview
        val preview = BotPreviewWidget((width - maxWidth) / 2, (height - maxHeight) / 2, (width * 0.4).toInt(), 0)
        preview.bots = bots
        preview.botId = selectedBot
        preview.botVariant = selectedVariant
        addRenderableWidget(preview)
        updatePreview(preview)

        // Bot listing
        val list = BotListWidget(
            preview.right + 4, (height - maxHeight) / 2, maxWidth - preview.width, maxHeight
        )
        list.selectedBot = selectedBot
        list.selectedVariant = selectedVariant
        list.onHover = { }
        list.onCategoryChange = { category ->
            if (category != preview.addonId) {
                preview.viewCategory(category)
                updatePreview(preview)
            }
        }
        list.onChange = { botId, variant ->
            selectedBot = botId
            selectedVariant = variant
            preview.botId = botId
            preview.botVariant = variant
            updatePreview(preview)
        }
        list.setBots(bots)
        addRenderableWidget(list)

        // Title
        addRenderableWidget(
            StringWidget(
                list.x,
                list.y - 20,
                list.width,
                20,
                Component.literal("Select a bot"),
                font
            ).alignCenter()
        )

        // Search bar
        val searchBar = EditBox(font, list.x, list.y + list.height, list.width, searchBarHeight, Component.literal("Search") )
        searchBar.setHint(Component.literal("Search..").withStyle(ChatFormatting.DARK_GRAY))
        searchBar.setResponder { name ->
            list.scrollAmount = 0.0
            searchText = clean(name)

            val dev = searchText.startsWith("dev:")
            if (dev) searchText = clean(searchText.removePrefix("dev:"))
            list.showDev = dev

            val matchesList = list.excluded.any { excluded ->
                searchText == clean(excluded.toString())
                        || searchText.equals(clean(excluded.path), ignoreCase = true)
                        || (bots[excluded]?.let { bot -> searchText.equals(clean(bot.name), ignoreCase = true) } ?: false)
            }
            list.showExcluded = matchesList

            if (searchText.isBlank()) {
                list.visibleCategories = mutableSetOf()
            } else {
                val filtered = bots.filter { botFilter(it) }
                list.visibleCategories = filtered.keys.map { it.namespace }.toMutableSet()
            }
            list.setBots(if (searchText.isBlank()) bots else bots.filter { botFilter(it) })
        }
        addRenderableWidget(searchBar)
    }

    override fun keyPressed(keyCode: Int, scanCode: Int, modifiers: Int): Boolean {
        if (keyCode == GLFW.GLFW_KEY_ENTER && this.focused is EditBox) {
            val handled = bots.filter { botFilter(it) }.keys.firstOrNull()?.let { selectedBot = it; closeScreen(); true } ?: false
            return handled
        }
        return super.keyPressed(keyCode, scanCode, modifiers)
    }

    override fun onClose() {
        ClientPlayNetworking.send(BotListSelectPacket(selectMenu.data.bot, selectedBot, selectedVariant))
        super.onClose()
    }

    fun closeScreen() {
        Minecraft.getInstance().setScreen(null)
    }

    fun updateBots(elements: Map<ResourceId, AddonBotEntry>) {
        loading = false
        bots.clear()
        bots.putAll(elements)
        refresh()
    }

    override fun render(guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        if (!loading) {
            super.render(guiGraphics, mouseX, mouseY, partialTick)
        } else {
            guiGraphics.drawCenteredString(font, "Loading..", width / 2, height / 2, 0xFFFFFF)
        }
    }

    companion object {
        init {
            // BotListPacket response
            ClientPackets.listen(BotListPacket.type) { packet, _ ->
                val screen = (Minecraft.getInstance().screen as? BotSelectScreen) ?: return@listen
                screen.updateBots(packet.bots)
            }
        }
    }
}