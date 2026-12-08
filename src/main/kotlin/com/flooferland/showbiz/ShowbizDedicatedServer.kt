package com.flooferland.showbiz

import net.fabricmc.api.DedicatedServerModInitializer

class ShowbizDedicatedServer : DedicatedServerModInitializer {
    override fun onInitializeServer() {
        Showbiz.log.debug("Dedicated server started")
    }
}