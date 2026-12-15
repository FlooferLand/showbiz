package com.flooferland.showbiz.registry

import com.flooferland.showbiz.utils.Extensions.forceLoad
import com.flooferland.showbiz.utils.rl
import net.minecraft.core.registries.Registries
import net.minecraft.resources.ResourceLocation
import net.minecraft.tags.TagKey
import net.minecraft.world.level.block.Block

sealed class ModBlockTags {
    data object SoundDampening : ModBlockTags("sound_dampening")

    val id: ResourceLocation
    val key: TagKey<Block>
    constructor(name: String) {
        id = rl(name)
        key = TagKey.create(Registries.BLOCK, id)
    }

    fun matches(other: TagKey<Block>): Boolean =
        other == key

    override fun equals(other: Any?): Boolean {
        if (other is TagKey<*>) return other == key
        return super.equals(other)
    }

    companion object {
        fun register() {
            ModBlockTags::class.forceLoad()
        }
    }
}