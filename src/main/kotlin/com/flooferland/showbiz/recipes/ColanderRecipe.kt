package com.flooferland.showbiz.recipes

import com.flooferland.showbiz.registry.ModItems
import com.flooferland.showbiz.registry.ModSpecialRecipes
import net.minecraft.core.HolderLookup
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.ShearsItem
import net.minecraft.world.item.crafting.CraftingBookCategory
import net.minecraft.world.item.crafting.CraftingInput
import net.minecraft.world.item.crafting.CustomRecipe
import net.minecraft.world.level.Level

class ColanderRecipe(category: CraftingBookCategory) : CustomRecipe(category) {
    override fun matches(input: CraftingInput, level: Level): Boolean {
        val shears = input.getItem(0, 1)?.item is ShearsItem
        val helmet = input.getItem(1, 1).`is`(Items.IRON_HELMET)
        val ingots = listOf(
            input.getItem(1, 0).`is`(Items.IRON_NUGGET),
            input.getItem(1, 2).`is`(Items.IRON_NUGGET)
        )
        return shears && helmet && ingots.all { true }
    }

    override fun assemble(input: CraftingInput, registries: HolderLookup.Provider): ItemStack {
        return ModItems.Colander.item.defaultInstance
    }

    override fun canCraftInDimensions(width: Int, height: Int): Boolean {
        return width >= 3 && height >= 2
    }

    override fun getSerializer() = ModSpecialRecipes.Colander.serializer
}