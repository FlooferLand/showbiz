package com.flooferland.showbiz.types.lights

import com.flooferland.showbiz.registry.ModClientLights
import com.flooferland.showbiz.types.light.*
import foundry.veil.api.client.render.VeilRenderSystem
import foundry.veil.api.client.render.light.data.AreaLightData
import foundry.veil.api.client.render.light.data.LightData
import foundry.veil.api.client.render.light.data.PointLightData
import foundry.veil.api.client.render.light.renderer.LightRenderHandle
import foundry.veil.fabric.event.FabricVeilRenderLevelStageEvent
import net.minecraft.util.Mth
import org.joml.Vector3d
import java.util.concurrent.ConcurrentHashMap

internal object VeilLightBackend : BaseLightBackend(ModClientLights.BackendType.Veil) {
    val handles = ConcurrentHashMap<ILightEmitter, LightRenderHandle<*>>()

    init {
        FabricVeilRenderLevelStageEvent.EVENT.register { stage, renderer, source, stack, fc, fc2, i, tracker, camera, frustum ->

        }
    }

    override fun reset() {
        handles.values.forEach { it.free() }
        handles.clear()
    }

    override fun addLight(emitter: ILightEmitter, light: AbstractLight) {
        val data: LightData = when (light) {
            is PointLight -> PointLightData()
            is SpotLight -> runCatching { foundry.veil.api.client.render.light.data.SpotLightData() }.getOrNull() ?: AreaLightData()
            is AreaLight -> AreaLightData()
        }
        veilConfigureLight(emitter, data, light)

        val handle = VeilRenderSystem.renderer().getLightRenderer().addLight(data)
        handles[emitter] = handle
    }

    override fun removeLight(emitter: ILightEmitter, light: AbstractLight) {
        handles[emitter]?.free()
        handles.remove(emitter)
    }

    override fun postRender(emitter: ILightEmitter, light: AbstractLight) {
        val handle = handles[emitter] ?: return
        veilConfigureLight(emitter, handle.lightData, light)
    }

    private fun veilConfigureLight(emitter: ILightEmitter, data: LightData, light: AbstractLight) {
        if (level == null) return
        val inscattering = 3f
        val brightness = light.intensity * if (light.enabled) 3f else 0f
        val occlusion = light.shadows
        val position = getPos(emitter, light) ?: return

        data.setColor(light.color.pack())

        when (light) {
            is PointLight -> if (data is PointLightData) {
                runCatching { data.inscatteringStrength = inscattering }
                data.brightness = brightness
                data.radius = light.radius
                data.setOcclusionEnabled(occlusion)

                data.position = Vector3d(position)
            }

            is AreaLight -> if (data is AreaLightData) {
                runCatching { data.inscatteringStrength = 0f }
                data.brightness = brightness
                data.distance = light.range
                data.setSize(light.size.x.toDouble() * 0.48f, light.size.y.toDouble() * 0.48f)  // "In blocks" MY ASS
                data.setOcclusionEnabled(occlusion)

                data.position.set(Vector3d(position))
                data.orientation.set(getOrientation(emitter, light) ?: return)
            }

            // NOTE: Spotlights only exist in modern Veil
            is SpotLight -> runCatching { if (data is foundry.veil.api.client.render.light.data.SpotLightData) {
                data.inscatteringStrength = inscattering
                data.brightness = brightness
                data.distance = light.range

                data.size = light.angle * Mth.DEG_TO_RAD
                data.angle = 10f * Mth.DEG_TO_RAD
                data.setOcclusionEnabled(occlusion)

                data.positionMutable.set(Vector3d(position))
                data.orientationMutable.set(getOrientation(emitter, light) ?: return)
            } }
        }
    }
}