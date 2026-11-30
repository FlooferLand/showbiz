package com.flooferland.showbiz.types.updateindicator

import com.flooferland.showbiz.utils.ShowbizEnv
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.phys.Vec3
import java.util.*

/** For network performance testing so I can visually see every time the client receives a packet from a block */
class DevUpdateIndicator(val owner: BlockEntity, val configure: ConfigureState.() -> Unit) {
    val state = ConfigureState()
    class ConfigureState {
        var connectionTracker = 0
        var nbtTracker = 0
        var pos: Vec3? = null
        fun pos(x: Double, y: Double, z: Double) {
            pos = Vec3(x, y, z)
        }
    }

    init {
        if (ShowbizEnv.isDev()) {
            configure(state)
            indicators[owner] = this
        }
    }

    fun connection() {
        state.connectionTracker = 0
    }

    fun saveAdditional() {

    }

    fun loadAdditional() {
        if (!ShowbizEnv.isDev()) return
        if (owner.level is ServerLevel) {
            indicators.remove(owner)
            return
        }
        configure(state)
        state.nbtTracker = 0
    }

    companion object {
        val indicators = WeakHashMap<BlockEntity, DevUpdateIndicator>()
    }
}