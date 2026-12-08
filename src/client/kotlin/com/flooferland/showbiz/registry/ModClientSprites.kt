package com.flooferland.showbiz.registry

import com.flooferland.showbiz.utils.Extensions.forceLoad
import com.flooferland.showbiz.utils.rl
import net.minecraft.client.gui.components.WidgetSprites
import net.minecraft.resources.ResourceLocation

sealed class ModClientSprites {
    object Button : ModClientSprites("widget/button")
    object ButtonDisabled : ModClientSprites("widget/button_disabled")
    object ButtonHighlighted : ModClientSprites("widget/button_highlighted")

    val id: ResourceLocation
    constructor(id: String) {
        this.id = rl(id)
        entries += this
    }

    companion object {
        val entries = mutableSetOf<ModClientSprites>()
        val button = WidgetSprites(Button.id, ButtonDisabled.id, ButtonHighlighted.id)
        fun register() {
            ModClientSprites::class.forceLoad()
        }
    }
}