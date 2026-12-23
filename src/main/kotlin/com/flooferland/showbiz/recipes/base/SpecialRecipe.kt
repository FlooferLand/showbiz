package com.flooferland.showbiz.recipes.base

import net.minecraft.core.NonNullList
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.crafting.CraftingBookCategory
import net.minecraft.world.item.crafting.CraftingInput
import net.minecraft.world.item.crafting.CustomRecipe
import net.minecraft.world.item.crafting.RecipeSerializer

abstract class SpecialRecipe(category: CraftingBookCategory, @JvmField val serializer: RecipeSerializer<*>) : CustomRecipe(category) {
    /**
     * Utility because [getRemainingItems] is very annoying.
     * Returns true if the item should be retained in the crafting grid.
     */
    open fun selectRemaining(stack: ItemStack): Boolean? = null

    override fun getRemainingItems(input: CraftingInput): NonNullList<ItemStack> {
        if (selectRemaining(ItemStack.EMPTY) == null) return super.getRemainingItems(input)

        val list = NonNullList.withSize(input.size(), ItemStack.EMPTY)
        for ((i, stack) in input.items().withIndex()) {
            if (selectRemaining(stack) ?: false) {
                list[i] = stack.copyWithCount(1).consumeAndReturn(1, null)
            }
        }
        return list
    }
    override fun getSerializer() = serializer
}