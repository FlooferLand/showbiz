package com.flooferland.showbiz.screens

import com.flooferland.showbiz.ClientPackets
import com.flooferland.showbiz.Showbiz
import com.flooferland.showbiz.registry.ModClientLights
import com.flooferland.showbiz.registry.ModConfig
import com.flooferland.showbiz.registry.PermissionSelector
import com.flooferland.showbiz.utils.Extensions.bold
import com.flooferland.showbiz.utils.Extensions.gold
import com.flooferland.showbiz.utils.Extensions.gray
import com.flooferland.showbiz.utils.Extensions.literal
import com.flooferland.showbiz.utils.Extensions.literalParens
import com.flooferland.showbiz.utils.Extensions.plus
import com.flooferland.showbiz.utils.Extensions.yellow
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.components.*
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import nl.adaptivity.xmlutil.core.impl.multiplatform.name
import kotlin.reflect.KMutableProperty1
import kotlin.reflect.KProperty1
import kotlin.reflect.full.memberProperties

typealias Category = String

class ShowbizConfigScreen(val parent: Screen? = null) : Screen("Showbiz Config".literal) {
    val defaultConfig = ModConfig.default
    val config = Showbiz.config.clone()

    val configEntries = mutableMapOf<Category, MutableList<ConfigWidget>>()

    val categoryButtons = mutableListOf<Button>()
    var selectedCategory: String? = null

    var backendName: StringWidget? = null

    data class ConfigWidget(
        val name: String,
        val widget: AbstractWidget,
        var nameWidget: StringWidget? = null,
        var defaultWidget: StringWidget? = null,
        var defaultValue: Any? = null
    )

    override fun isPauseScreen() = parent?.isPauseScreen ?: false

    override fun init() {
        categoryButtons.clear()
        configEntries.clear()
        clearWidgets()

        runCatching {
            for (categoryProp in ModConfig::class.memberProperties) {
                val category = categoryProp.get(config) ?: continue
                val defaultCategory = categoryProp.get(defaultConfig) ?: continue

                val categoryName = categoryProp.name.replaceFirstChar { it.uppercase() }
                categoryAddWidgets(categoryName, category, defaultCategory)
            }
        }.onFailure { Showbiz.log.error("Failure adding config categories", it) }

        // Placing the UI

        // Logo
        val logoText = "Showbiz".literal.yellow.bold
        val logo = StringWidget(10, (font.lineHeight / 2) + 2, font.width(logoText), font.lineHeight, logoText, font)
        addRenderableWidget(logo)

        // Categories and widgets
        if (configEntries.isEmpty()) Minecraft.getInstance().setScreen(parent)
        var xAcc = logo.right
        for ((categoryIndex, categoryName) in configEntries.keys.withIndex()) {
            val widgets = configEntries[categoryName] ?: continue
            widgets.firstOrNull()?.widget?.isFocused = true

            if (selectedCategory == null) selectedCategory = categoryName

            // Category button
            val categoryWidth = font.width(categoryName) + 10
            val categoryButton = Button.builder(categoryName.literal)
                { b ->
                    selectedCategory = categoryName
                    categoryButtons.forEach { button -> button.active = (button != b) }
                    configEntries.forEach { (category, widgets) ->
                        widgets.forEach {
                            it.nameWidget?.visible = category == selectedCategory
                            it.defaultWidget?.visible = category == selectedCategory
                            it.widget.visible = category == selectedCategory
                        }
                    }
                    backendName?.visible = categoryName == ModConfig.Light::class.name
                }
                .pos(10 + xAcc, 0)
                .size(categoryWidth, 20)
                .build()
            categoryButton.active = (categoryName != selectedCategory)
            addRenderableWidget(categoryButton)
            categoryButtons.add(categoryButton)
            xAcc += categoryWidth

            // Widgets
            var y = categoryButton.bottom + 3
            for (entry in widgets) {
                val (name, widget) = entry
                val x = 10

                val nameText = Component.translatable("config.prop.${categoryName.lowercase()}.$name").string.literalParens()
                val nameWidget = StringWidget(x, y, width - x, 20, nameText, font).alignLeft()
                nameWidget.visible = (selectedCategory == categoryName)
                addRenderableWidget(nameWidget)
                entry.nameWidget = nameWidget
                y += font.lineHeight

                val defaultValue = when (entry.defaultValue) {
                    true -> "on"
                    false -> "off"
                    else -> entry.defaultValue.toString()
                }
                val defaultText = "Default: $defaultValue".literal.gray
                val defaultWidget = StringWidget(x, y, width - x, 20, defaultText, font).alignLeft()
                defaultWidget.visible = (selectedCategory == categoryName)
                addRenderableWidget(defaultWidget)
                entry.defaultWidget = defaultWidget
                y += (font.lineHeight * 2f).toInt()

                widget.x = x
                widget.y = y
                widget.visible = (selectedCategory == categoryName)
                addRenderableWidget(widget)
                y += 25
            }
        }

        // Category specific
        run {
            val x = 10
            val y = (height - font.lineHeight) - 10
            val text = "Current backend: ".literal + ModClientLights.backend.type.name.literal.gold
            val backendWidget = StringWidget(x, y, width - x, font.lineHeight * 2, text, font).alignLeft()
            backendWidget.visible = false
            addRenderableWidget(backendWidget)
            backendName = backendWidget
        }
    }

    private fun categoryAddWidgets(categoryName: String, category: Any, defaultCategory: Any) {
        for (prop in category::class.memberProperties) {
            val propName = prop.name.literal
            val propValue = prop.getter.call(category) ?: continue
            val propDefaultValue = prop.getter.call(defaultCategory)

            @Suppress("UNCHECKED_CAST")
            val widget = when (propValue) {
                is Boolean -> Checkbox.builder("Enable".literal.gray, font)
                    .selected(propValue)
                    .onValueChange { _, bool ->
                        setProp(prop, propName, category, bool)
                    }
                    .build()
                is PermissionSelector -> CycleButton.builder<PermissionSelector> { it.name.literal }
                    .withInitialValue(propValue)
                    .withValues(PermissionSelector.entries)
                    .create("Minimum".literal) { _, value ->
                        setProp(prop, propName, category, value)
                    }
                else -> { Showbiz.log.error("Prop of this type does not exist for ${propName.string}"); continue }
            }

            val widgets = configEntries.getOrPut(categoryName) { mutableListOf() }
            widgets.add(ConfigWidget(prop.name, widget, defaultValue = propDefaultValue))
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun getProp(prop: KProperty1<*, *>, propName: Component, category: Any): Any? {
        return (prop as? KMutableProperty1<Any, Any>)?.get(category).also {
            if (it == null) Showbiz.log.error("Failed to get '${propName.string}'")
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun setProp(prop: KProperty1<*, *>, propName: Component, category: Any, value: Any) {
        val mutableProp = prop as? KMutableProperty1<Any, Any>
        if (mutableProp == null) {
            Showbiz.log.error("Failed to set '${propName.string}'")
            return
        }

        mutableProp.set(category, value)
        saveAndUpdate()
    }

    fun saveAndUpdate() {
        Showbiz.log.debug("Updated config")
        Showbiz.config = config.clone()
        Showbiz.config.save()
        ClientPackets.sendCapabilities()
        ModClientLights.reload()
    }

    override fun removed() {
        saveAndUpdate()
        super.removed()
    }

    override fun onClose() {
        Minecraft.getInstance().setScreen(parent)
    }
}