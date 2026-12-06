package com.flooferland.showbiz.entities

import com.flooferland.showbiz.ClientWorldRender
import com.flooferland.showbiz.registry.ModClientEntities
import com.flooferland.showbiz.types.IBot
import com.flooferland.showbiz.types.IBotAttachment
import com.flooferland.showbiz.types.ResourceId
import com.flooferland.showbiz.types.math.Vec2f
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.syncher.SynchedEntityData
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntityDimensions
import net.minecraft.world.entity.Pose
import net.minecraft.world.level.Level
import net.minecraft.world.phys.Vec3
import software.bernie.geckolib.animatable.GeoEntity
import software.bernie.geckolib.animation.AnimatableManager
import software.bernie.geckolib.util.GeckoLibUtil
import java.util.*
import java.util.concurrent.atomic.AtomicInteger

class DecorEntity(level: Level, val boneName: String? = null, val decorId: Id = Id.PomPom, val owner: IBot? = null) : Entity(ModClientEntities.Decor.type, level), GeoEntity {
    override fun isInvulnerable() = true
    override fun shouldBeSaved() = false
    override fun shouldRender(x: Double, y: Double, z: Double) = true
    override fun defineSynchedData(builder: SynchedEntityData.Builder) = Unit
    override fun readAdditionalSaveData(compound: CompoundTag) = Unit
    override fun addAdditionalSaveData(compound: CompoundTag) = Unit

    val size = Vec2f(0.4f, 0.8f)

    override fun isPushable() = false
    override fun isPickable() = false
    override fun isAttackable() = false
    override fun canBeCollidedWith() = false
    override fun canBeHitByProjectile() = false
    override fun getDimensions(pose: Pose): EntityDimensions = EntityDimensions.fixed(size.x, size.y)
    override fun registerControllers(controllers: AnimatableManager.ControllerRegistrar?) = Unit
    override fun getAnimatableInstanceCache() = cache

    private var botId: ResourceId? = null

    enum class Id {
        PomPom
    }

    val cache = GeckoLibUtil.createInstanceCache(this)!!
    var oldPos = Vec3.ZERO!!
    var newPos = Vec3.ZERO!!

    init {
        id = nextEntityId.getAndDecrement()
        botId = owner?.botId
        refreshDimensions()
    }

    fun moveDecor(bonePos: Vec3) {
        val bonePos = bonePos.add(0.0, (-size.y).toDouble(), 0.0)
        newPos = bonePos
    }

    override fun tick() {
        super.tick()
        val level = level() ?: return
        val entities = decorEntities[owner]
        if (owner?.botOwnerId?.isRemoved(level) != false || entities?.contains(this) != true || botId != owner.botId) {
            entities?.remove(this)
            remove(RemovalReason.DISCARDED)
            return
        }
    }

    companion object {
        val decorEntities = WeakHashMap<IBot, MutableSet<DecorEntity>>()
        val decorTick = object : IBotAttachment {
            override fun tick(bot: IBot) {
                val level = bot.botLevel as? ClientLevel ?: return
                val botId = bot.botId ?: return
                val entities = decorEntities[bot] ?: mutableSetOf()

            }
        }

        /**
         * Workaround required for shaders to work.
         * Called at the end of world rendering
         */
        fun moveAll(ctx: ClientWorldRender.RenderContext) = with(ctx) {
            decorEntities.forEach { (botEntity, entities) ->
                entities.forEach { it.moveTo(it.newPos) }
            }
        }

        fun spawn(owner: IBot, attachedTo: String, decorId: Id) {
            val level = owner.botLevel as? ClientLevel ?: return
            val pos = owner.botPos ?: return
            val entity = DecorEntity(level, attachedTo, decorId, owner)
            entity.moveTo(pos)
            level.addEntity(entity)

            val entities = decorEntities[owner] ?: mutableSetOf()
            entities.add(entity)
            decorEntities[owner] = entities
        }

        /// Required to manually set the ID because the client assign its ID to the player and causes the player to freeze
        private val nextEntityId = AtomicInteger(-2000)
    }
}