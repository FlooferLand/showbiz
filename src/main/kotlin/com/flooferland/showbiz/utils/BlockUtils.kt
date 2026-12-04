package com.flooferland.showbiz.utils

import com.flooferland.showbiz.types.connection.data.PackedAudioData
import net.minecraft.core.BlockPos
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.phys.Vec3
import kotlin.math.abs
import kotlin.math.pow

object BlockUtils {
    fun getTransmission(level: ServerLevel, from: Vec3, to: Vec3, source: BlockPos? = null): Float {
        val direction = to.subtract(from).normalize()
        val reference = if (abs(direction.y) < 0.9)
            Vec3(0.0, 1.0, 0.0) else Vec3(1.0, 0.0, 0.0)

        val side = direction.cross(reference).normalize().scale(0.8)
        val up = direction.cross(side.normalize()).normalize().scale(0.6)

        val offsets = listOf(
            Vec3.ZERO,
            side, side.scale(-1.0),
            up, up.scale(-1.0)
        )
        return offsets
            .map { offset -> 1f - getOcclusion(level, from.add(offset), to.add(offset), source) }
            .average().toFloat()
    }

    fun getOcclusion(level: ServerLevel, from: Vec3, to: Vec3, source: BlockPos? = null): Float {
        val direction = to.subtract(from)
        val length = direction.length()
        if (length <= 0.0001) return 1f

        val steps = (length * 3).toInt().coerceIn(1, PackedAudioData.MAX_DISTANCE.toInt())
        var blockedSamples = 0
        val speakerPos = BlockPos.containing(from)
        val listenerPos = BlockPos.containing(to)

        var lastPosition = from
        for (i in 0..steps) {
            val delta = i.toDouble() / steps
            val position = from.add(direction.scale(delta))
            val blockPos = BlockPos.containing(position)
            val blockState = level.getBlockState(blockPos)
            val blocked = run {
                val source = blockPos == speakerPos || blockPos == listenerPos
                val solid = blockState.isCollisionShapeFullBlock(level, blockPos) && blockState.canOcclude()
                !source && solid
            }

            // DEBUG ONLY
            /*if (source != null && level.getBlockEntity(source) is SpeakerBlockEntity) {
                var color = if (blocked) CommonColors.RED else CommonColors.GREEN
                color = Color4.fromPacked(color)
                    .darken(Random.nextFloat() * 0.8f)
                    .pack()
                DebugDraw.line(lastPosition, position, color)
            }*/

            if (blocked) blockedSamples++
            lastPosition = position
        }

        // Percentage of how much of the sound is kept per block
        val keep = 0.5
        val blockedLength = length * blockedSamples / steps
        return (1.0 - keep.pow(blockedLength)).toFloat()
    }
}