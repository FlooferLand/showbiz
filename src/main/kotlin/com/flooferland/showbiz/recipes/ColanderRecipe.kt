package com.flooferland.showbiz.recipes

import com.flooferland.showbiz.registry.ModItems
import com.flooferland.showbiz.registry.ModSpecialRecipes
import net.minecraft.core.HolderLookup
import net.minecraft.core.NonNullList
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.crafting.*
import net.minecraft.world.level.Level

class ColanderRecipe(category: CraftingBookCategory) : CustomRecipe(category) {
    override fun matches(input: CraftingInput, level: Level): Boolean {
        val pattern = ShapedRecipePattern.of(
            mapOf(
                'N' to Ingredient.of(Items.IRON_NUGGET),
                'H' to Ingredient.of(Items.IRON_HELMET),
                'S' to Ingredient.of(Items.SHEARS)
            ),
            " S ",
            "NHN"
        )
        return pattern.matches(input)
    }

    override fun assemble(input: CraftingInput, registries: HolderLookup.Provider): ItemStack {
        return ModItems.Colander.item.defaultInstance
    }

    override fun getRemainingItems(input: CraftingInput): NonNullList<ItemStack> {
        val list = NonNullList.withSize(input.size(), ItemStack.EMPTY)
        for ((i, stack) in input.items().withIndex()) {
            if (stack.item == Items.SHEARS) {
                list[i] = stack.copyWithCount(1).consumeAndReturn(1, null)
                break
            }
        }
        return list
    }

    override fun canCraftInDimensions(width: Int, height: Int): Boolean {
        return width >= 3 && height >= 2
    }

    override fun getSerializer() = ModSpecialRecipes.Colander.serializer
}