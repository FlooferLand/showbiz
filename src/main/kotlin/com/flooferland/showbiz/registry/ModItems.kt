package com.flooferland.showbiz.registry

import com.flooferland.showbiz.components.FloodlightComponent
import com.flooferland.showbiz.components.OptionBlockPos
import com.flooferland.showbiz.components.PlushComponent
import com.flooferland.showbiz.components.PropComponent
import com.flooferland.showbiz.datagen.providers.ItemProvider.ItemModelId
import com.flooferland.showbiz.items.*
import com.flooferland.showbiz.utils.Extensions.forceLoad
import com.flooferland.showbiz.utils.rl
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.resources.ResourceKey
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.item.Item
import net.minecraft.world.item.Item.Properties
import net.minecraft.world.item.Items

enum class ModItems {
    Wand(
        "wand", ::WandItem,
        { stacksTo(1).component(ModComponents.BlockOwner.type, OptionBlockPos.EMPTY) },
        model = ItemModelId.Custom
    ),
    Reel(
        "reel", ::ReelItem,
        { stacksTo(1).component(ModComponents.FileName.type, "") },
        model = ItemModelId.Custom
    ),
    EnderEarl(
        "ender_earl", ::EnderEarl,
        { stacksTo(24) },
        model = ItemModelId.Generated,
        hideFromPlayer = true
    ),
    Plush(
        "plush", ::PlushItem,
        { stacksTo(1).component(ModComponents.Plush.type, PlushComponent(rl("mitzi"))) },
        model = ItemModelId.Custom,
        hideFromPlayer = true
    ),
    Bot(
        "bot", ::BotItem,
        { stacksTo(1) },
        model = ItemModelId.Generated
    ),
    Prop(
        "prop", ::PropItem,
        { stacksTo(1).component(ModComponents.Prop.type, PropComponent(rl("moonshine"))) },
        model = ItemModelId.Custom,
        hideFromPlayer = true
    ),
    Floodlight(
        "floodlight", ::FloodlightItem,
        { stacksTo(1).component(ModComponents.Floodlight.type, FloodlightComponent()) },
        model = ItemModelId.Generated
    ),
    Colander(
        "colander", ::ColanderItem,
        { stacksTo(8) },
        model = ItemModelId.Generated
    )
    ;

    val id: ResourceLocation
    val item: Item
    var model: ItemModelId? = null
    var hideFromPlayer: Boolean = false
    constructor(name: String, constructor: (ResourceLocation, Properties) -> Item, properties: Properties.() -> Properties, model: ItemModelId = ItemModelId.Generated, hideFromPlayer: Boolean = false) {
        this.id = rl(name)
        this.model = model;
        this.hideFromPlayer = hideFromPlayer

        val baseProps = Properties()
        this.item = Items.registerItem(
            ResourceKey.create(BuiltInRegistries.ITEM.key(), this.id),
            //? if >1.21.9 {
            /*constructor, properties(this.id, baseProps)
            *///?} else {
            constructor(this.id, properties(baseProps))
            //?}
        )
    }

    companion object {
        fun register() {
            ModItems::class.forceLoad()
        }
    }
}