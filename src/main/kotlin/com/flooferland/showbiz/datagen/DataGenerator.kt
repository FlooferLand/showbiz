package com.flooferland.showbiz.datagen

import com.flooferland.showbiz.Showbiz.MOD_ID
import com.flooferland.showbiz.datagen.blocks.CustomBlockModel
import com.flooferland.showbiz.datagen.blocks.CustomBlockModel.Model
import com.flooferland.showbiz.datagen.providers.*
import com.flooferland.showbiz.registry.*
import com.flooferland.showbiz.utils.Extensions.blockPath
import com.flooferland.showbiz.utils.Extensions.itemPath
import com.google.common.hash.Hashing
import com.google.gson.JsonParser
import com.mojang.serialization.JsonOps
import kotlinx.io.bytestring.encodeToByteString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.data.CachedOutput
import net.minecraft.data.registries.VanillaRegistries
import net.minecraft.resources.RegistryOps
import net.minecraft.world.item.crafting.Recipe
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.div

object DataGenerator {
    fun check(basePath: Path) {
        val dataRoot = basePath / "data" / MOD_ID
        val assetsRoot = basePath / "assets" / MOD_ID

        // Checking recipes
        val lookupProvider = VanillaRegistries.createLookup()
        val ops = RegistryOps.create(JsonOps.INSTANCE, lookupProvider)
        val errors = mutableSetOf<String>()
        for (modRecipe in ModRecipes.entries) {
            val stack = modRecipe.outputProvider()
            val itemId = BuiltInRegistries.ITEM.getKey(stack.item)
            val filename = "${modRecipe.customId ?: itemId.path}.json"
            val expectedPath = dataRoot / "recipe" / filename
            if (!Files.exists(expectedPath)) {
                errors += "No recipe found at '$expectedPath'"
                continue
            }

            val result = runCatching {
                val jsonString = Files.readString(expectedPath)
                val jsonElement = JsonParser.parseString(jsonString)
                val result = Recipe.CODEC.parse(ops, jsonElement)
                result.ifError { error("Malformed file: ${it.message()}") }
            }
            result.onFailure { err ->
                errors += "Failed to read '$filename': $err"
            }
        }
        println("Recipe validation found ${errors.size} errors")
        for (error in errors) {
            println("[ RECIPE ] $error")
        }
    }

    fun generate(output: CachedOutput, basePath: Path) {
        val dataRoot = basePath / "data" / MOD_ID
        val assetsRoot = basePath / "assets" / MOD_ID
        val json = Json { prettyPrint = true }
        var warnCount = 0
        fun log(message: String, tag: String? = null) = println((tag?.let { "[ $it ] " } ?: "") + message)
        fun warn(message: String) {
            log(message, tag = "/!\\")
            warnCount += 1
        }
        fun writeAsset(path: Path, data: JsonObject?) {
            if (data == null) {
                warn("JSON is null for path '${path.fileName}'")
                return
            }
            log("Writing '$path'", tag = "...")
            val bytes = json.encodeToString(data).encodeToByteString().toByteArray()
            val hash = Hashing.sha256().hashBytes(bytes)
            output.writeIfNeeded(path, bytes, hash)
        }

        // Generation
        for (modBlock in ModBlocks.entries) {
            val builder = CustomBlockModel.BlockStateBuilder(modBlock)
            val block = (modBlock.block as? CustomBlockModel)
            block?.modelBlockStates(builder, modBlock.id)
            block?.modelBlockStates(builder)
            val defaultState = builder.defaultStateId

            // Item ('items/' entry)
            val itemJson = ItemProvider.generateItem(defaultState.itemPath())
            val itemPath = assetsRoot / "items" / "${modBlock.id.path}.json"
            writeAsset(itemPath, itemJson)

            // Models
            if (modBlock.model?.type == BlockProvider.BlockModelType.None) continue
            if (!(modBlock.model?.noBlockState ?: false)) {
                // States and models
                if (builder.states.isNotEmpty()) {
                    val stateJson = BlockProvider.generateStates(modBlock, builder.states)
                    if (stateJson != null) {
                        val statePath = assetsRoot / "blockstates" / "${modBlock.id.path}.json"
                        writeAsset(statePath, stateJson)
                    } else warn("States JSON is null for block ${modBlock.id}")

                    // Write a block model for every state
                    for (state in builder.states) {
                        val modelJson = BlockProvider.generateBlockModel(modBlock, state.state.model) ?: continue
                        val modelPath = assetsRoot / "models" / "block" / "${state.name}.json"
                        writeAsset(modelPath, modelJson)
                    }
                } else {
                    // Default / empty state
                    val stateJson = BlockProvider.generateStates(modBlock, listOf())
                    val statePath = assetsRoot / "blockstates" / "${modBlock.id.path}.json"
                    writeAsset(statePath, stateJson)

                    // Default / empty model
                    val modelJson = BlockProvider.generateBlockModel(modBlock, Model(builder).texture(modBlock.id))
                    if (modelJson != null) {
                        val modelPath = assetsRoot / "models" / "block" / "${modBlock.id.path}.json"
                        writeAsset(modelPath, modelJson)
                    } else warn("Model JSON is null for block ${modBlock.id}")
                }

                // Item model
                if (!(modBlock.model?.noItemModel ?: false)) {
                    val itemModelJson = BlockProvider.generateBlockItemModel(modBlock, defaultState.blockPath())
                    val itemModelPath = assetsRoot / "models" / "item" / "${modBlock.id.path}.json"
                    writeAsset(itemModelPath, itemModelJson)
                }
            }

            // Loot table (block drops)
            val blockDrop = LootTableProvider.generateBlockDrops(modBlock)
            val lootTablePath = dataRoot / "loot_table" / "blocks" / "${modBlock.id.path}.json"
            writeAsset(lootTablePath, blockDrop)
        }
        for (modItem in ModItems.entries) {
            // Model
            val modelJson = ItemProvider.generateModel(modItem.model!!, modItem.id)
            val modelPath = assetsRoot / "models" / "item" / "${modItem.id.path}.json"
            writeAsset(modelPath, modelJson)

            // Item
            val itemJson = ItemProvider.generateItem(modItem.id.itemPath())
            val itemPath = assetsRoot / "items" / "${modItem.id.path}.json"
            writeAsset(itemPath, itemJson)
        }
        for (musicDisc in ModMusicDiscs.entries) {
            // Model
            val modelJson = ItemProvider.generateModel(ItemProvider.ItemModelId.MusicDisc, musicDisc.id)
            val modelPath = assetsRoot / "models" / "item" / "${musicDisc.id.path}.json"
            writeAsset(modelPath, modelJson)

            // Item
            val itemJson = ItemProvider.generateItem(musicDisc.id.itemPath())
            val itemPath = assetsRoot / "items" / "${musicDisc.id.path}.json"
            writeAsset(itemPath, itemJson)

            // Song
            val songJson = JukeboxSongsProvider.generateSong(musicDisc)
            val songsPath = dataRoot / "jukebox_song" / "${musicDisc.id.path}.json"
            writeAsset(songsPath, songJson)
        }

        // Recipes
        for (modRecipe in ModRecipes.entries) {
            // Validation
            run {
                // IDs
                for (ingredient in modRecipe.fetchIngredients()) {
                    ingredient.item?.let { item ->
                        if (!BuiltInRegistries.ITEM.containsKey(item)) error("Recipe ingredient item '${ingredient.item}' does not exist in the Minecraft registry for recipe '${modRecipe.name}'")
                    }
                    // TODO: Add tag checking for ingredients in datagen
                    /*ingredient.tag?.let { tag ->
                    val key = TagKey.create(Registries.ITEM, tag)
                    if (!BuiltInRegistries.ITEM.tags.anyMatch { it.first == key }) error("Recipe tag '${ingredient.tag}' does not exist in the Minecraft registry for recipe '${recipe.name}'")
                }*/
                }
                // Shaped
                if (modRecipe.data is ModRecipes.ShapedRecipeData) {
                    for (char in modRecipe.data.lines.joinToString("")) {
                        if (!modRecipe.data.mapping.keys.contains(char.toString()) && char != ' ') {
                            error("No idea what to map '$char' to for recipe '${modRecipe.name}'")
                        }
                    }
                }
            }

            // Recipe creation
            val stack = modRecipe.outputProvider()
            val itemId = BuiltInRegistries.ITEM.getKey(stack.item)
            val recipe = RecipeProvider.buildRecipe(modRecipe, stack)
            val recipePath = dataRoot / "recipe" / "${modRecipe.customId ?: itemId.path}.json"
            writeAsset(recipePath, recipe)
        }
        for (modRecipe in ModSpecialRecipes.entries) {
            val recipe = buildJsonObject {
                put("type", modRecipe.id.toString())
            }
            val recipePath = dataRoot / "recipe" / "${modRecipe.id.path}.json"
            writeAsset(recipePath, recipe)
        }

        // Sounds
        run {
            val soundsJson = buildJsonObject {
                for (sound in ModSounds.entries) {
                    val generated = SoundProvider.generateSound(sound.sounds, sound.folder, procedural = sound.procedural) ?: continue
                    put(sound.id.path, generated)
                }
                for (disc in ModMusicDiscs.entries) {
                    val generated = SoundProvider.generateSound(arrayOf(disc.keyId), "music", stream = true) ?: continue
                    put(disc.id.path, generated)
                }
            }
            val soundsPath = assetsRoot / "sounds.json"
            writeAsset(soundsPath, soundsJson)
        }

        // End message
        println("Finished data generation with $warnCount warnings")
    }
}