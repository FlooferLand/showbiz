package com.flooferland.showbiz.types.updateindicator

import com.flooferland.showbiz.Showbiz
import com.flooferland.showbiz.types.math.Color4l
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
        var sizeBytes: Long = 0L
        var color: Color4l = Color4l.BLACK

        fun pos(x: Double, y: Double, z: Double) {
            pos = Vec3(x, y, z)
        }
    }

    init {
        if (isEnabled()) {
            configure(state)
            indicators[owner] = this
        }
    }

    fun connection(data: ByteArray) {
        if (!isEnabled()) return
        state.connectionTracker = 0
        state.sizeBytes = data.size.toLong() * Byte.SIZE_BYTES
    }

    fun saveAdditional() {
        if (!isEnabled()) return
        if (owner.level is ServerLevel) {
            indicators.remove(owner)
            return
        }
    }

    fun loadAdditional() {
        if (!isEnabled()) return
        if (owner.level is ServerLevel) {
            indicators.remove(owner)
            return
        }

        configure(state)
        state.nbtTracker = 0
    }

    companion object {
        const val TRACKER_MAX = 20
        val indicators = WeakHashMap<BlockEntity, DevUpdateIndicator>()
        fun isEnabled(): Boolean {
            return Showbiz.config.debug.packetIndicators
        }
    }
}