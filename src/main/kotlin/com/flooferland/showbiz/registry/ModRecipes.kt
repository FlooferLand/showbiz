package com.flooferland.showbiz.registry

import com.flooferland.showbiz.components.PlushComponent
import com.flooferland.showbiz.components.PropComponent
import com.flooferland.showbiz.utils.rl
import com.flooferland.showbiz.utils.rlString
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.item.ItemStack

enum class ModRecipes {
    StagedBot(
        " _ ",
        "I-I",
        "IRI",
        mapOf(
            "_" to Ingredient(tag="wooden_pressure_plates"),
            "I" to Ingredient("iron_ingot"),
            "-" to Ingredient("iron_bars"),
            "R" to Ingredient("redstone"),
        ),
        outputItem = { ModBlocks.StagedBot.item.defaultInstance }
    ),
    Bot(
        "I-I",
        "IRI",
        mapOf(
            "I" to Ingredient("iron_ingot"),
            "-" to Ingredient("iron_bars"),
            "R" to Ingredient("redstone"),
        ),
        outputItem = { ModItems.Bot.item.defaultInstance }
    ),
    ReelToReel(
        "I I",
        "FCF",
        "XRX",
        mapOf(
            "C" to Ingredient("copper_ingot"),
            "I" to Ingredient("iron_bars"),
            "R" to Ingredient("redstone"),
            "F" to Ingredient(tag="fences"),
            "X" to Ingredient(tag="planks"),
        ),
        outputItem = { ModBlocks.ReelToReel.item.defaultInstance }
    ),
    Greybox(
        "GGG",
        "GRG",
        "GGG",
        mapOf(
            "G" to Ingredient("gray_concrete"),
            "R" to Ingredient("redstone"),
        ),
        outputItem = { ModBlocks.Greybox.item.defaultInstance }
    ),
    Speaker(
        "WIW",
        "W_W",
        "WRW",
        mapOf(
            "W" to Ingredient(tag="logs"),
            "R" to Ingredient("redstone"),
            "_" to Ingredient("dried_kelp"),
            "I" to Ingredient("iron_ingot"),
        ),
        outputItem = { ModBlocks.Speaker.item.defaultInstance }
    ),
    ShowParser(
        listOf(
            Ingredient("repeater"),
            Ingredient("redstone"),
            Ingredient("copper_ingot")
        ),
        outputItem = { ModBlocks.ShowParser.item.defaultInstance }
    ),
    ShowSelector(
        listOf(
            Ingredient(tag="buttons"),
            Ingredient("redstone"),
            Ingredient("copper_ingot")
        ),
        outputItem = { ModBlocks.ShowSelector.item.defaultInstance }
    ),
    CurtainBlock(
        "W-W",
        "W W",
        "W W",
        mapOf(
            "-" to Ingredient("chain"),
            "W" to Ingredient(tag="wool")
        ),
        outputItem = { ModBlocks.CurtainBlock.item.defaultInstance }
    ),
    CurtainControllerBlock(
        "I-I",
        "IOI",
        "I I",
        mapOf(
            "-" to Ingredient("chain"),
            "O" to Ingredient("iron_ingot"),
            "I" to Ingredient("stick")
        ),
        outputItem = { ModBlocks.CurtainController.item.defaultInstance }
    ),
    SpotlightBlock(
        listOf(
            Ingredient("redstone_lamp"),
            Ingredient("redstone"),
            Ingredient("copper_ingot")
        ),
        outputItem = { ModBlocks.Spotlight.item.defaultInstance }
    ),
    Floodlight(
        listOf(
            Ingredient("redstone_lamp"),
            Ingredient("redstone"),
            Ingredient("copper_ingot"),
            Ingredient(tag="dyes")
        ),
        outputItem = { ModItems.Floodlight.item.defaultInstance }
    ),
    BitViewBlock(
        "O-O",
        "-S-",
        "ORO",
        mapOf(
            "O" to Ingredient("copper_ingot"),
            "-" to Ingredient("stick"),
            "R" to Ingredient("redstone"),
            "S" to Ingredient("amethyst_shard"),
        ),
        outputItem = { ModBlocks.BitView.item.defaultInstance }
    ),
    ProgrammerBlock(
        "IAI",
        "FCF",
        "XRX",
        mapOf(
            "A" to Ingredient("amethyst_shard"),
            "C" to Ingredient("copper_ingot"),
            "I" to Ingredient("iron_bars"),
            "R" to Ingredient("redstone"),
            "F" to Ingredient(tag="fences"),
            "X" to Ingredient(tag="planks"),
        ),
        outputItem = { ModBlocks.Programmer.item.defaultInstance }
    ),
    Wand(
        " I ",
        " IR",
        " iC",
        mapOf(
            "I" to Ingredient("chain"),
            "R" to Ingredient("redstone"),
            "i" to Ingredient("lightning_rod"),
            "C" to Ingredient("copper_ingot")
        ),
        outputItem = { ModItems.Wand.item.defaultInstance }
    ),
    Reel(
        "KKK",
        "KOK",
        "KKK",
        mapOf(
            "K" to Ingredient("dried_kelp"),
            "O" to Ingredient("iron_nugget"),
        ),
        outputItem = { ModItems.Reel.item.defaultInstance }
    ),
    EnderEarl(
        listOf(
            Ingredient("yellow_dye"),
            Ingredient("ender_pearl")
        ),
        outputItem = { ModItems.EnderEarl.item.defaultInstance }
    ),

    // PLUSHIES
    MitziPlush(
        "WWW",
        "WDW",
        "WWW",
        mapOf("W" to Ingredient(tag="wool"), "D" to Ingredient("green_dye")),
        id = "plush_mitzi",
        outputItem = {
            ModItems.Plush.item.defaultInstance.apply { set(ModComponents.Plush.type, PlushComponent(rl("mitzi"))) }
        }
    ),
    MiniPlush(
        "WFW",
        "WDW",
        "WWW",
        mapOf("W" to Ingredient(tag="wool"), "F" to Ingredient("cyan_dye"), "D" to Ingredient("green_dye")),
        id = "plush_mini",
        outputItem = {
            ModItems.Plush.item.defaultInstance.apply { set(ModComponents.Plush.type, PlushComponent(rl("mini"))) }
        }
    ),
    DookPlush(
        "WWW",
        "WDW",
        "WWW",
        mapOf("W" to Ingredient(tag="wool"), "D" to Ingredient("brown_dye")),
        id = "plush_dook",
        outputItem = {
            ModItems.Plush.item.defaultInstance.apply {
                set(ModComponents.Plush.type, PlushComponent(rl("dook")))
            }
        }
    ),
    GullyDookPlush(
        "WFW",
        "WDW",
        "WWW",
        mapOf("W" to Ingredient(tag="wool"), "F" to Ingredient("cyan_dye"), "D" to Ingredient("brown_dye")),
        id = "plush_gully_dook",
        outputItem = {
            ModItems.Plush.item.defaultInstance.apply { set(ModComponents.Plush.type, PlushComponent(rl("gully_dook"))) }
        }
    ),

    // Props
    MoonshineProp(
        "W",
        "B",
        mapOf("W" to Ingredient(item="wheat"), "B" to Ingredient(item="barrel")),
        id = "moonshine_prop",
        outputItem = {
            ModItems.Prop.item.defaultInstance.apply { set(ModComponents.Prop.type, PropComponent(rl("moonshine"))) }
        }
    ),
    LargeRockProp(
        "BBB",
        "CCC",
        mapOf("C" to Ingredient(item="cobblestone"), "B" to Ingredient(item="stone_button")),
        id = "large_rock_prop",
        outputItem = {
            ModItems.Prop.item.defaultInstance.apply { set(ModComponents.Prop.type, PropComponent(rl("large_rock"))) }
        }
    ),
    MediumRockProp(
        "BB",
        "CC",
        mapOf("C" to Ingredient(item="cobblestone"), "B" to Ingredient(item="stone_button")),
        id = "medium_rock_prop",
        outputItem = {
            ModItems.Prop.item.defaultInstance.apply { set(ModComponents.Prop.type, PropComponent(rl("medium_rock"))) }
        }
    ),
    SmallRockProp(
        "B",
        "C",
        mapOf("C" to Ingredient(item="cobblestone"), "B" to Ingredient(item="stone_button")),
        id = "small_rock_prop",
        outputItem = {
            ModItems.Prop.item.defaultInstance.apply { set(ModComponents.Prop.type, PropComponent(rl("small_rock"))) }
        }
    ),
    SmittysBackdrop(
        "B",
        "C",
        mapOf("C" to Ingredient(item="red_concrete"), "B" to Ingredient(item="redstone_lamp")),
        id = "smittys_backdrop",
        outputItem = {
            ModItems.Prop.item.defaultInstance.apply { set(ModComponents.Prop.type, PropComponent(rl("smittys_backdrop"))) }
        }
    ),

    // DECORATIVE BLOCKS
    // TODO: Should automatically generate these by just specifying a material or something for each
    RedDoor(
        "DD",
        "DD",
        "CC",
        mapOf("D" to Ingredient(tag="red_concrete"), "C" to Ingredient("gray_concrete")),
        id = "red_door",
        outputItem = { ModDecoBlocks.RedDoor.entry.item.defaultInstance }
    ),
    VoronoiStripeBlock(
        "OB",
        "BO",
        mapOf("O" to Ingredient("orange_wool"), "B" to Ingredient("brown_wool")),
        id = "voronoi_stripe_block",
        outputItem = { ItemStack(ModDecoBlocks.VoronoiStripeCarpet.full.item, 8) }
    ),
    VoronoiStripeCarpet(
        "OB",
        "BO",
        mapOf("O" to Ingredient("orange_carpet"), "B" to Ingredient("brown_carpet")),
        id = "voronoi_stripe_carpet",
        outputItem = { ItemStack(ModDecoBlocks.VoronoiStripeCarpet.carpet.item, 8) }
    )
    ;

    val data: IRecipeData
    val outputProvider: () -> ItemStack
    val customId: String?

    /** Shaped recipe */
    constructor(line1: String, mapping: Map<String, Ingredient>, id: String? = null, outputItem: () -> ItemStack) : this(line1, "", "", mapping, id, outputItem) {}
    constructor(line1: String, line2: String, mapping: Map<String, Ingredient>, id: String? = null, outputItem: () -> ItemStack) : this(line1, line2, "", mapping, id, outputItem) {}
    constructor(line1: String, line2: String, line3: String, mapping: Map<String, Ingredient>, id: String? = null, outputItem: () -> ItemStack) {
        val lines = listOf(line1, line2, line3).filter { it.isNotBlank() }
        data = ShapedRecipeData(lines, mapping)
        customId = id
        outputProvider = outputItem
    }

    /** Shapeless recipe */
    constructor(ingredients: List<Ingredient>, id: String? = null, outputItem: () -> ItemStack) {
        data = ShapelessRecipeData(ingredients)
        customId = id
        outputProvider = outputItem
    }

    fun fetchIngredients(): List<Ingredient> = when (data) {
        is ShapedRecipeData -> data.mapping.values.toTypedArray().asList()
        is ShapelessRecipeData -> data.ingredients
    }

    sealed interface IRecipeData {
        val type: String
    }
    data class ShapedRecipeData(val lines: List<String>, val mapping: Map<String, Ingredient>, override val type: String = "crafting_shaped") : IRecipeData
    data class ShapelessRecipeData(val ingredients: List<Ingredient>, override val type: String = "crafting_shapeless") : IRecipeData
    data class Ingredient(var item: ResourceLocation? = null, val tag: ResourceLocation? = null) {
        init { if (item == null && tag == null) error("No ingredient string provided") }
        constructor(block: ModBlocks) : this(item = block.id)
        constructor(item: ModItems) : this(item = item.id)
        constructor(item: String? = null, tag: String? = null) : this(
            item = item?.let { rlString(it) },
            tag = tag?.let { rlString(it) }
        )

        @Suppress("POTENTIALLY_NON_REPORTED_ANNOTATION")
        @Deprecated("Unimplemented")
        override fun toString() = ""
    }
}