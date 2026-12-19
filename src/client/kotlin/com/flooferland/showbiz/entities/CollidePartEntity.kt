package com.flooferland.showbiz.entities

import com.flooferland.showbiz.Showbiz
import com.flooferland.showbiz.registry.ModClientEntities
import com.flooferland.showbiz.registry.ModSounds
import com.flooferland.showbiz.types.BitChartRegistry
import com.flooferland.showbiz.types.IBot
import com.flooferland.showbiz.types.OwnerId
import com.flooferland.showbiz.types.collidepart.CollidePartId
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.syncher.SynchedEntityData
import net.minecraft.sounds.SoundSource
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntityDimensions
import net.minecraft.world.entity.Pose
import net.minecraft.world.entity.player.Player
import net.minecraft.world.level.Level
import net.minecraft.world.phys.Vec3
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.sqrt

class CollidePartEntity(level: Level, val ownerId: OwnerId? = null, val partId: CollidePartId = CollidePartId.None, initialPos: Vec3? = null) : Entity(ModClientEntities.CollidePart.type, level) {
    override fun isInvulnerable() = true
    override fun shouldBeSaved() = false
    override fun shouldRender(x: Double, y: Double, z: Double) = setupFinished
    override fun defineSynchedData(builder: SynchedEntityData.Builder) = Unit
    override fun readAdditionalSaveData(compound: CompoundTag) = Unit
    override fun addAdditionalSaveData(compound: CompoundTag) = Unit

    override fun isPushable() = false
    override fun isPickable() = setupFinished
    override fun isAttackable() = setupFinished
    override fun canBeCollidedWith() = false
    override fun canCollideWith(entity: Entity) = setupFinished && ((entity is CollidePartEntity) || (entity is Player))
    override fun canBeHitByProjectile() = true
    override fun getDimensions(pose: Pose): EntityDimensions =
        targetSize.let { EntityDimensions.fixed(
            it.x.toFloat().coerceIn(0.1f..1f),
            it.y.toFloat().coerceIn(0.1f..1f)
        ) }

    val colliding = mutableSetOf<Entity>()
    val used = mutableSetOf<Entity>()
    val ignored = mutableSetOf<Entity>()
    var setupFinished = false
    var targetPos = Vec3.ZERO!!
    var targetSize = Vec3(0.1, 0.1, 0.1)
    var lastHitTime: Int = 0
    var hitDirection = Vec3.ZERO!!
    var punched = false

    init {
        id = nextEntityId.getAndDecrement()
        if (partId == CollidePartId.None) remove(RemovalReason.DISCARDED)
        initialPos?.let {
            setPos(it)
            setOldPosAndRot()
            targetPos = it
        }
        refreshDimensions()
    }

    override fun interact(player: Player, hand: InteractionHand): InteractionResult {
        if (!setupFinished) return InteractionResult.PASS
        colliding += player
        punched = true
        return InteractionResult.SUCCESS
    }

    override fun hurt(source: DamageSource, amount: Float): Boolean {
        if (!setupFinished) return false
        val attacker = source.entity ?: return false
        if (attacker is Player) {
            punched = true
            colliding += attacker
        }
        return false
    }

    override fun tick() {
        val level = level() ?: return
        if (ownerId?.isRemoved(level) != false) {
            remove(RemovalReason.DISCARDED)
            return
        }

        refreshDimensions()
        setPos(targetPos)
        if (!setupFinished && tickCount > 5 && position() != Vec3.ZERO) {
            setupFinished = true
        }

        val boxCollisions = level.getEntities(this, boundingBox).filter { it != this }
        colliding += boxCollisions.filter { it.position() != position() }  // Filter prevents a weird bug triggering all of them at once upon join
        used.removeIf { it !in colliding }
        ignored.removeIf { it !in colliding }

        val newCollisions = colliding.filter { it !in used && it !in ignored }
        if (newCollisions.isNotEmpty() && Showbiz.config.audio.playBotEffects && setupFinished) run check@ {
            val hitter = newCollisions.first()
            val hitDir = calculateHitDirection(hitter)

            val forceV = abs(hitDir.y.toFloat())
            val forceH = hitDir.horizontalDistance().toFloat()
            val force = forceH + (forceV * 4f)
            val strength = force * if (hitDir.y.toFloat() < 0.0f) 1.5f else 0.2f
            val (downHitVolume, downHitPitch) = run downhit@ {
                val hitFreq = ((tickCount - lastHitTime) / 8f).coerceIn(0.1f, 1.0f)
                val volume = (hitFreq * strength * 1.5f).coerceIn(0.05f, 1.0f)
                val pitch = 1f + (level.random.nextFloat() - level.random.nextFloat()) * 0.05f
                Pair(volume, pitch)
            }
            if (strength < 0.1f) {
                ignored += newCollisions
                return@check
            }

            when (partId) {
                CollidePartId.Cymbal -> {
                    if (downHitVolume > 0.4) {
                        level.playLocalSound(x, y, z, ModSounds.Cymbal.event, SoundSource.BLOCKS, downHitVolume, downHitPitch, false)
                        used += newCollisions
                    } else {
                        ignored += newCollisions
                    }
                }
                CollidePartId.Snare -> {
                    level.playLocalSound(x, y, z, ModSounds.Snare.event, SoundSource.BLOCKS, downHitVolume * 0.8f, downHitPitch, false)
                    used += newCollisions
                }
                CollidePartId.Kick -> {
                    level.playLocalSound(x, y, z, ModSounds.Kick.event, SoundSource.BLOCKS, downHitVolume, downHitPitch, false)
                    used += newCollisions
                }
                CollidePartId.HiHat -> {
                    val show = (ownerId as? IBot)?.show
                    val closed = show != null
                            && show.data.mapping == BitChartRegistry.RAE_ID
                            && show.data.signal.frameHas(32) // Dook High Hat Close
                    val sound = if (closed) ModSounds.HihatClosed else ModSounds.HihatOpen
                    level.playLocalSound(x, y, z, sound.event, SoundSource.BLOCKS, downHitVolume * 0.5f, downHitPitch, false)
                    used += newCollisions
                }
                CollidePartId.Boop if punched -> {
                    level.playLocalSound(x, y, z, ModSounds.Honk.event, SoundSource.BLOCKS, 1.0f, 1.0f, false)
                    used += newCollisions
                }
                else -> {}
            }

            if (used.isNotEmpty()) {
                lastHitTime = tickCount
                hitDirection = hitDir
            }
        }
        colliding.clear()
        punched = false
    }

    fun calculateHitDirection(hitter: Entity): Vec3 {
        if (punched) return hitter.lookAngle.normalize()
        val force = hitter.deltaMovement
        val length = sqrt(force.x * force.x + force.y * force.y + force.z * force.z)
        return if (length > 0.01) {
            Vec3(force.x / length, force.y / length, force.z / length).scale(length * 3.0)
        } else { // Fallback in case hitter wasn't moving
            val dir = position().subtract(hitter.position()).normalize()
            Vec3(dir.x, dir.y, dir.z).scale(0.2)
        }
    }

    companion object {
        /// Required to manually set the ID because the client assign its ID to the player and causes the player to freeze
        private val nextEntityId = AtomicInteger(-1000)
    }
}