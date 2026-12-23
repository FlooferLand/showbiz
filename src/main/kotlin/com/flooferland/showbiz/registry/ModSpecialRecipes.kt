package com.flooferland.showbiz.registry

import com.flooferland.showbiz.recipes.ColanderModifyRecipe
import com.flooferland.showbiz.recipes.ColanderRecipe
import com.flooferland.showbiz.recipes.base.SpecialRecipe
import com.flooferland.showbiz.utils.Extensions.forceLoad
import com.flooferland.showbiz.utils.rl
import net.minecraft.core.Registry
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.item.crafting.CraftingBookCategory
import net.minecraft.world.item.crafting.RecipeSerializer
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer

// NOTE: Datagen needs to run for new recipes added

sealed class ModSpecialRecipes<T: SpecialRecipe> {
    object Colander : ModSpecialRecipes<ColanderRecipe>("colander", ::ColanderRecipe)
    object ColanderModify : ModSpecialRecipes<ColanderModifyRecipe>("colander_modify", ::ColanderModifyRecipe)
    ;

    val id: ResourceLocation
    val serializer: RecipeSerializer<T>
    constructor(id: String, factory: (CraftingBookCategory, RecipeSerializer<*>) -> T) {
        this.id = rl(id)
        this.serializer = Registry.register(BuiltInRegistries.RECIPE_SERIALIZER, this.id, SimpleCraftingRecipeSerializer { factory(it, serializer) })
        entries += this
    }

    companion object {
        val entries = mutableSetOf<ModSpecialRecipes<*>>()
        fun register() {
            ModSpecialRecipes::class.forceLoad()
        }
    }
}