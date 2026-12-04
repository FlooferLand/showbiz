package com.flooferland.showbiz.utils

import com.flooferland.showbiz.utils.Extensions.forceLoad
import net.minecraft.network.chat.Component
import net.minecraft.util.CommonColors
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * Very hard to visualize some things while modding sometimes.
 *
 * These functions should be able to be called from anywhere, even the server.
 *
 * This class mainly keeps track of things that should render, see `DebugDrawRenderer
 *
 * Everything uses world coordinates
 */
object DebugDraw {
    val enabled get() = ShowbizEnv.isDev()

    val queued = ConcurrentLinkedQueue<RenderTask>()

    sealed class RenderTask {
        var lingerSeconds = 1f

        data class Text(val pos: Vec3, val text: Component) : RenderTask()
        data class Line(val start: Vec3, val end: Vec3, val color: Int, val depth: Boolean) : RenderTask()
        data class Box(val pos: Vec3, val bounds: AABB, val color: Int, val depth: Boolean) : RenderTask()
    }

    fun text(pos: Vec3, text: Component) {
        if (!enabled) return
        queued += RenderTask.Text(pos, text)
    }
    fun line(start: Vec3, end: Vec3, color: Int = CommonColors.RED, depth: Boolean = true) {
        if (!enabled) return
        queued += RenderTask.Line(start, end, color, depth)
    }
    fun box(pos: Vec3, bounds: AABB, color: Int = CommonColors.RED, depth: Boolean = true) {
        if (!enabled) return
        queued += RenderTask.Box(pos, bounds, color, depth)
    }

    fun register() {
        DebugDraw::class.forceLoad()
    }
}