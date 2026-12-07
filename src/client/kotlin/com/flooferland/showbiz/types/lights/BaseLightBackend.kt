package com.flooferland.showbiz.types.lights

import com.flooferland.showbiz.Showbiz
import com.flooferland.showbiz.registry.ModClientLights
import com.flooferland.showbiz.types.OwnerId
import com.flooferland.showbiz.types.light.*
import com.flooferland.showbiz.utils.Extensions.literal
import com.flooferland.showbiz.utils.ShowbizEnv
import dev.ryanhcode.sable.companion.ClientSubLevelAccess
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.world.level.redstone.Redstone
import org.joml.Quaternionf
import org.joml.Vector3f
import kotlin.math.abs

sealed class BaseLightBackend(val type: ModClientLights.BackendType) {
    /** Always keeps lights loaded otherwise sleeps and removes them on low brightness */
    open val keepLights = true

    /** Called when the player switches to this backend */
    open fun load() {}

    /** Called when the player switches to another backend */
    open fun unload() {}

    /** Called before [load], and after [unload] */
    open fun reset() {}

    open fun addLight(emitter: ILightEmitter, light: AbstractLight) {}
    open fun removeLight(emitter: ILightEmitter, light: AbstractLight) {}

    open fun preRender(emitter: ILightEmitter, light: AbstractLight) {}
    open fun renderPointlight(emitter: ILightEmitter, light: PointLight) {}
    open fun renderSpotlight(emitter: ILightEmitter, light: SpotLight) {}
    open fun renderArealight(emitter: ILightEmitter, light: AreaLight) {}
    open fun postRender(emitter: ILightEmitter, light: AbstractLight) {}

    val level: ClientLevel? get() = Minecraft.getInstance().level
    val preferShadows get() = Showbiz.config.light.shadows

    protected fun log(text: String) {
        if (ShowbizEnv.isDev())
            Minecraft.getInstance()?.player?.displayClientMessage(text.literal, true)
    }

    protected fun getPos(emitter: ILightEmitter, light: AbstractLight): Vector3f? {
        val ownerId = OwnerId.ofLight(emitter) ?: return null
        val level = level ?: return null
        var pos = light.localPos.toVector3f()
        run sable@ {
            val subLevel = ownerId.grabSubLevel(level) ?: return@sable
            pos = subLevel.logicalPose().orientation().transform(pos)
        }
        return ownerId.grabPos(level)?.toVector3f()?.add(pos)
    }

    protected fun getDirection(emitter: ILightEmitter, light: AbstractLight): Vector3f? {
        val ownerId = OwnerId.ofLight(emitter) ?: return null
        val direction = light.getDirection()?.toVector3f() ?: return null
        val level = level ?: return null
        run sable@ {
            val subLevel = ownerId.grabSubLevel(level) as? ClientSubLevelAccess ?: return@sable
            return subLevel.renderPose().orientation().transform(direction)
        }
        return direction
    }

    protected fun getOrientation(emitter: ILightEmitter, light: AbstractLight): Quaternionf? {
        val ownerId = OwnerId.ofLight(emitter) ?: return null
        val direction = getDirection(emitter, light)?.negate() ?: return null
        val level = level ?: return null

        val up = if (abs(direction.dot(Vector3f(0f, 1f, 0f))) > 0.99f)
            Vector3f(0f, 0f, 1f)
        else
            Vector3f(0f, 1f, 0f)
        return Quaternionf().identity().lookAlong(direction, up)
    }

    protected fun getPower(redstone: Int) =
        if (redstone > Redstone.SIGNAL_NONE) redstone / Redstone.SIGNAL_MAX.toFloat() else 1f
}