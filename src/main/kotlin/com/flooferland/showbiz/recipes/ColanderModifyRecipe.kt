package com.flooferland.showbiz.recipes

import com.flooferland.showbiz.components.ColanderComponent
import com.flooferland.showbiz.items.ColanderItem
import com.flooferland.showbiz.recipes.base.SpecialRecipe
import com.flooferland.showbiz.registry.ModComponents
import com.flooferland.showbiz.registry.ModItems
import com.flooferland.showbiz.utils.Extensions.applyComponent
import com.flooferland.showbiz.utils.Extensions.getItemOrEmpty
import net.minecraft.core.HolderLookup
import net.minecraft.util.CommonColors
import net.minecraft.util.FastColor
import net.minecraft.world.item.DyeItem
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.ShearsItem
import net.minecraft.world.item.crafting.CraftingBookCategory
import net.minecraft.world.item.crafting.CraftingInput
import net.minecraft.world.item.crafting.RecipeSerializer
import net.minecraft.world.level.Level

class ColanderModifyRecipe(category: CraftingBookCategory, serializer: RecipeSerializer<*>) : SpecialRecipe(category, serializer) {
    data class FoundColander(val stack: ItemStack, val column: Int, val row: Int)

    fun findColander(input: CraftingInput): FoundColander? {
        val columns = input.width()
        val rows = input.height()
        for (column in 0 until columns) {
            for (row in 0 until rows) {
                val stack = input.getItemOrEmpty(column, row)
                if (stack.`is`(ModItems.Colander.item)) {
                    return FoundColander(stack, column, row)
                }
            }
        }
        return null
    }

    fun getNeighbour(input: CraftingInput, column: Int, row: Int, default: () -> ItemStack?): ItemStack? {
        val stack = input.getItemOrEmpty(column, row)
        if (stack.isEmpty || stack.item is DyeItem) return default()
        if (stack.item is ShearsItem) return null
        return stack.copy()
    }

    override fun matches(input: CraftingInput, level: Level): Boolean {
        return findColander(input) != null
    }

    override fun assemble(input: CraftingInput, registries: HolderLookup.Provider): ItemStack {
        val colander = findColander(input) ?: return ItemStack.EMPTY

        // Getting the colander
        val stack = colander.stack.copyWithCount(1)
        val comp = stack.get(ModComponents.Colander.type)?.copy() ?: ColanderComponent()
        val ogComp = comp.copy()

        // Finding the color
        val colors = input.items().map { it.item }.filterIsInstance<DyeItem>().map { it.dyeColor.textureDiffuseColor }
        var color = colors.firstOrNull() ?: CommonColors.WHITE
        for (c in colors) color = FastColor.ARGB32.average(color, c)

        // Finding modifications
        comp.north = getNeighbour(input, colander.column, colander.row + 1) { ogComp.north }
        comp.south = getNeighbour(input, colander.column, colander.row - 1) { ogComp.south }
        comp.east = getNeighbour(input, colander.column + 1, colander.row) { ogComp.east }
        comp.west = getNeighbour(input, colander.column - 1, colander.row) { ogComp.west }
        comp.color = color

        // Applying changes to the stack
        stack.applyComponent(ModComponents.Colander.type, comp)
        return stack
    }

    override fun selectRemaining(stack: ItemStack): Boolean? {
        return stack.item !is ColanderItem
    }

    override fun canCraftInDimensions(width: Int, height: Int): Boolean {
        return width >= 2 && height >= 2
    }
}