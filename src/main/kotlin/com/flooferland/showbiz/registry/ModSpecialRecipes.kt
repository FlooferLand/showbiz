package com.flooferland.showbiz.registry

import com.flooferland.showbiz.recipes.ColanderRecipe
import com.flooferland.showbiz.utils.Extensions.forceLoad
import com.flooferland.showbiz.utils.rl
import net.minecraft.core.Registry
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.item.crafting.CraftingRecipe
import net.minecraft.world.item.crafting.RecipeSerializer
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer

// NOTE: Datagen needs to run for new recipes added

sealed class ModSpecialRecipes<T: CraftingRecipe> {
    object Colander : ModSpecialRecipes<ColanderRecipe>("colander", ::ColanderRecipe)
    ;

    val id: ResourceLocation
    val serializer: RecipeSerializer<T>
    constructor(id: String, factory: SimpleCraftingRecipeSerializer.Factory<T>) {
        this.id = rl(id)
        this.serializer = Registry.register(BuiltInRegistries.RECIPE_SERIALIZER, this.id, SimpleCraftingRecipeSerializer(factory))
        entries += this
    }

    companion object {
        val entries = mutableSetOf<ModSpecialRecipes<*>>()
        fun register() {
            ModSpecialRecipes::class.forceLoad()
        }
    }
}