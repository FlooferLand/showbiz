package com.flooferland.showbiz.recipes

import com.flooferland.showbiz.recipes.base.SpecialRecipe
import com.flooferland.showbiz.registry.ModItems
import net.minecraft.core.HolderLookup
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.crafting.*
import net.minecraft.world.level.Level

class ColanderRecipe(category: CraftingBookCategory, serializer: RecipeSerializer<*>) : SpecialRecipe(category, serializer) {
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

    override fun selectRemaining(stack: ItemStack): Boolean? {
        return stack.item == Items.SHEARS
    }

    override fun canCraftInDimensions(width: Int, height: Int): Boolean {
        return width >= 3 && height >= 2
    }
}