package com.flooferland.showbiz

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents
import java.util.*

object ShowbizServer {
    /** Players that can join despite having the wrong Showbiz build version or a wrong addon version */
    val allowedBadPlayers = mutableMapOf<UUID, Long>()

    fun onInitialize() {
        ServerTickEvents.END_WORLD_TICK.register { level ->
            if (allowedBadPlayers.isEmpty()) return@register
            allowedBadPlayers.entries.removeIf { it.value <= 0L }
            for ((uuid, ticks) in allowedBadPlayers) {
                allowedBadPlayers[uuid] = ticks - 1
            }
        }
    }
}