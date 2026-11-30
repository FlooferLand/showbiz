package com.flooferland.showbiz.types.light

import com.flooferland.showbiz.types.OwnerId
import net.minecraft.core.BlockPos
import net.minecraft.world.level.Level
import net.minecraft.world.phys.Vec3

data class LightUpdateContext(
    val ownerId: OwnerId,
    val level: Level,
    val blockPos: BlockPos,
    val pos: Vec3,
)
