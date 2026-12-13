package com.flooferland.showbiz.datagen.providers

import com.flooferland.showbiz.registry.ModBlocks
import com.flooferland.showbiz.registry.ModDecoBlocks
import net.fabricmc.fabric.api.datagen.v1.FabricDataOutput
import net.fabricmc.fabric.api.datagen.v1.provider.FabricModelProvider
import net.minecraft.core.Direction
import net.minecraft.data.models.BlockModelGenerators
import net.minecraft.data.models.ItemModelGenerators
import net.minecraft.data.models.blockstates.*
import net.minecraft.data.models.model.ModelLocationUtils
import net.minecraft.data.models.model.ModelTemplates
import net.minecraft.data.models.model.TextureMapping
import net.minecraft.data.models.model.TexturedModel
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.DiodeBlock
import net.minecraft.world.level.block.state.properties.BlockStateProperties

class ModelProvider(output: FabricDataOutput) : FabricModelProvider(output) {
    override fun generateBlockStateModels(generator: BlockModelGenerators) {
        makeDiode(generator, ModBlocks.ShowParser.block)
        makeLit(generator, ModBlocks.DanceFloorLight.block)
        with(ModBlocks.CurtainBlock) {
            generator.skipAutoItemBlock(block)
            makeIronBars(generator, block)
        }

        // Decoration blocks
        for (entry in ModDecoBlocks.entries) {
            entry.addBlockModels(generator)
        }
    }

    override fun generateItemModels(generator: ItemModelGenerators) {
        generator.generateFlatItem(ModBlocks.ShowParser.item, ModelTemplates.FLAT_ITEM)

        // Decoration blocks
        for (entry in ModDecoBlocks.entries) {
            entry.addItemModels(generator)
        }
    }

    fun makeIronBars(generator: BlockModelGenerators, block: Block) {
        fun makeVariant(dir: Direction?): Variant {
            val value = when (dir) {
                Direction.NORTH -> ModelLocationUtils.getModelLocation(block, "_north")
                Direction.SOUTH -> ModelLocationUtils.getModelLocation(block, "_south")
                Direction.WEST -> ModelLocationUtils.getModelLocation(block, "_west")
                Direction.EAST -> ModelLocationUtils.getModelLocation(block, "_east")
                null -> ModelLocationUtils.getModelLocation(block)
                else -> throw NotImplementedError()
            }
            return Variant.variant().with(VariantProperties.MODEL, value)
        }

        val north = Condition.condition().term(BlockStateProperties.NORTH, true)
        val south = Condition.condition().term(BlockStateProperties.SOUTH, true)
        val west = Condition.condition().term(BlockStateProperties.WEST, true)
        val east = Condition.condition().term(BlockStateProperties.EAST, true)
        generator.blockStateOutput.accept(
            MultiPartGenerator.multiPart(block)
                .with(makeVariant(null))
                .with(north, makeVariant(Direction.NORTH))
                .with(south, makeVariant(Direction.SOUTH))
                .with(west, makeVariant(Direction.WEST))
                .with(east, makeVariant(Direction.EAST))
        )
    }

    fun makeLit(generator: BlockModelGenerators, block: Block) {
        val base = TexturedModel.CUBE.create(block, generator.modelOutput)
        val lit = generator.createSuffixedVariant(block, "_on", ModelTemplates.CUBE_ALL) { TextureMapping.cube(it) }
        generator.blockStateOutput.accept(
            MultiVariantGenerator.multiVariant(block).with(
                BlockModelGenerators.createBooleanModelDispatch(
                    BlockStateProperties.LIT,
                    lit,
                    base
                )
            )
        )

    }

    fun makeDiode(generator: BlockModelGenerators, block: Block) {
        val facing = PropertyDispatch.property(BlockStateProperties.HORIZONTAL_FACING)
            .select(Direction.NORTH, Variant.variant().with(VariantProperties.Y_ROT, VariantProperties.Rotation.R180))
            .select(Direction.SOUTH, Variant.variant())
            .select(Direction.EAST, Variant.variant().with(VariantProperties.Y_ROT, VariantProperties.Rotation.R270))
            .select(Direction.WEST, Variant.variant().with(VariantProperties.Y_ROT, VariantProperties.Rotation.R90))

        generator.blockStateOutput.accept(
            MultiVariantGenerator.multiVariant(block)
                .with(BlockModelGenerators.createBooleanModelDispatch(
                    DiodeBlock.POWERED,
                    ModelLocationUtils.getModelLocation(block, "_on"),
                    ModelLocationUtils.getModelLocation(block, "_off")
                ))
                .with(facing)
        )
    }
}