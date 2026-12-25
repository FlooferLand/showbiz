package com.flooferland.showbiz.registry

import com.flooferland.showbiz.Showbiz
import com.flooferland.showbiz.types.IRLights
import com.flooferland.showbiz.types.OwnerId
import com.flooferland.showbiz.types.light.*
import com.flooferland.showbiz.types.lights.BaseLightBackend
import com.flooferland.showbiz.types.lights.IRLightBackend
import com.flooferland.showbiz.types.lights.VanillaLightBackend
import com.flooferland.showbiz.types.lights.VeilLightBackend
import com.flooferland.showbiz.utils.Extensions.forceLoad
import com.flooferland.showbiz.utils.ShowbizEnv
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientBlockEntityEvents
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents
import net.fabricmc.fabric.api.client.rendering.v1.InvalidateRenderStateCallback
import net.minecraft.ChatFormatting
import net.minecraft.client.GraphicsStatus
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.network.chat.Component
import java.util.concurrent.ConcurrentHashMap

object ModClientLights {
    val lights = ConcurrentHashMap<ILightEmitter, AbstractLight>()
    var backend = findBackend()
        public get
        private set

    enum class BackendType { Vanilla, Veil, IRLights }

    fun findBackend(): BaseLightBackend {
        val config = Showbiz.config.light
        if (config.forceVanillaLighting) return VanillaLightBackend

        val allowIRLights = ShowbizEnv.hasIRLights() && !IRLights.shadersDisabled()
        val allowVeil = ShowbizEnv.hasVeil()

        fun get(type: BackendType, load: () -> BaseLightBackend): BaseLightBackend? =
            runCatching { load() }.getOrElse { Showbiz.log.error("Failed to load the $type backend: ", it); null }

        return when {
            config.preferVeil && allowVeil -> get(BackendType.Veil) { VeilLightBackend }
            config.preferIRLights && allowIRLights -> get(BackendType.IRLights) { IRLightBackend }
            allowVeil -> get(BackendType.Veil) { VeilLightBackend }
            allowIRLights -> get(BackendType.IRLights) { IRLightBackend }
            else -> null
        } ?: VanillaLightBackend
    }

    fun register() {
        VanillaLightBackend::class.forceLoad()
        reload()

        // Adding lights
        LightManager.addLight = addLight@ { emitter, light ->
            addLight(emitter)
        }
        ClientBlockEntityEvents.BLOCK_ENTITY_LOAD.register { entity, _ ->
            val emitter = entity as? ILightEmitter ?: return@register
            addLight(emitter)
        }
        ClientEntityEvents.ENTITY_LOAD.register { entity, _ ->
            val emitter = entity as? ILightEmitter ?: return@register
            addLight(emitter)
        }

        // Cleaning up lights
        ClientBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register { entity, _ ->
            val emitter = entity as? ILightEmitter ?: return@register
            removeLight(emitter)
        }
        ClientEntityEvents.ENTITY_UNLOAD.register { entity, _ ->
            val emitter = entity as? ILightEmitter ?: return@register
            removeLight(emitter)
        }
        ClientTickEvents.END_WORLD_TICK.register { level ->
            lights.entries.removeIf { (emitter, light) ->
                val ownerId = OwnerId.ofLight(emitter)
                if (ownerId?.isRemoved(level) ?: true) {
                    backend.removeLight(emitter, light)
                    return@removeIf true
                }
                false
            }
        }

        // Reloading
        InvalidateRenderStateCallback.EVENT.register {
            Minecraft.getInstance().execute { reload() }
        }

        // Remaking all the lights
        ClientPlayConnectionEvents.DISCONNECT.register { listener, minecraft ->
            minecraft.execute { reload() }
        }
        ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register { minecraft, level ->
            minecraft.execute { reload() }
        }
    }

    fun addLight(emitter: ILightEmitter, light: AbstractLight? = null) {
        val light = light ?: emitter.lightManager.lights.firstOrNull() ?: return
        if (!lights.containsKey(emitter)) {
            lights[emitter] = light
            if (light.enabled) {
                Minecraft.getInstance().execute { backend.addLight(emitter, light) }
            }
        }
    }

    fun removeLight(emitter: ILightEmitter) {
        lights[emitter]?.let { backend.removeLight(emitter, it) }
        lights.remove(emitter)
    }

    fun emit(level: ClientLevel, delta: Float) {
        val fastGraphics = Minecraft.getInstance()?.options?.graphicsMode()?.get() == GraphicsStatus.FAST
        for ((emitter, light) in lights) {
            // Updating lights
            val ownerId = OwnerId.ofLight(emitter) ?: continue
            val ctx = LightUpdateContext(
                ownerId, level,
                blockPos = ownerId.grabBlockPos(level) ?: continue,
                pos = ownerId.grabPos(level) ?: continue
            )
            emitter.clientUpdateLights(ctx, delta)

            // Sleeping
            val alpha = if (light.enabled) (light.color.a / 255f) * light.intensity.coerceAtMost(1f) else 0f
            val threshold = if (fastGraphics) 0.05f else 0.01f
            when {
                alpha <= threshold && !light.currentlySleeping -> {
                    backend.removeLight(emitter, light)
                    light.currentlySleeping = true
                }
                alpha > threshold * 1.5f && light.currentlySleeping -> {
                    backend.addLight(emitter, light)
                    light.currentlySleeping = false
                }
            }

            // Rendering
            backend.preRender(emitter, light)
            if (!light.currentlySleeping && light.visible) {
                when (light) {
                    is PointLight -> backend.renderPointlight(emitter, light)
                    is SpotLight -> backend.renderSpotlight(emitter, light)
                    is AreaLight -> backend.renderArealight(emitter, light)
                }
            }
            backend.postRender(emitter, light)
        }
    }

    /** Updates the backend and reloads everything */
    fun reload() {
        val newBackend = findBackend()
        if (backend != newBackend) {
            Showbiz.log.debug("Switching to light backend '{}'", newBackend::class.simpleName)

            // Unloading the old backend
            lights.forEach { (ownerId, light) -> backend.removeLight(ownerId, light) }
            backend.unload()
            backend.reset()

            // Loading the new backend
            newBackend.reset()
            newBackend.load()
            backend = newBackend
            if (backend.keepLights)
                lights.forEach { (ownerId, light) -> backend.addLight(ownerId, light) }

            // Backend-specific cases
            val player = Minecraft.getInstance()?.player ?: return
            fun warn(text: String) =
                player.displayClientMessage(Component.literal("Showbiz warning: $text").withStyle(ChatFormatting.GOLD), false)
            when (backend.type) {
                BackendType.Vanilla -> {}
                BackendType.Veil -> if (ShowbizEnv.hasIris()) {
                    warn("Iris is known to break the Veil light engine")
                }
                BackendType.IRLights -> if (IRLights.shadersDisabled()) {
                    warn("You need to patch a shader using the J menu for IRLights to work")
                    warn("We don't recommend using IRLights as it's been discontinued")
                }
            }
        }
    }
}