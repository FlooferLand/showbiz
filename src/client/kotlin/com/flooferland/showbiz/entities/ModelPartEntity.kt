package com.flooferland.showbiz.entities

import com.flooferland.showbiz.network.packets.ModelPartInteractPacket
import com.flooferland.showbiz.registry.ModClientEntities
import com.flooferland.showbiz.types.OwnerId
import com.flooferland.showbiz.utils.Extensions.divide
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.chat.Component
import net.minecraft.network.syncher.SynchedEntityData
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

/**
 * Similar to Minecraft's InteractionEntity / DisplayEntity. <br/>
 * Simple light-weight entityType to register physical interactions. <br/>
 * Spawned and filled out by [com.flooferland.showbiz.types.ClientModelPartInstance]
 */
class ModelPartEntity(level: Level, val partId: String? = null, val position: Vec3? = null, var size: Vec3? = null, ownerId: OwnerId? = null) : Entity(ModClientEntities.ModelPart.type, level) {
    override fun defineSynchedData(builder: SynchedEntityData.Builder) = Unit
    override fun readAdditionalSaveData(compound: CompoundTag) = Unit
    override fun addAdditionalSaveData(compound: CompoundTag) = Unit

    lateinit var ownerId: OwnerId
    var displayName: String? = null

    init {
        id = nextEntityId.getAndDecrement()
        if (ownerId != null) {
            this.ownerId = ownerId
            size?.let { size = size?.divide(8.0) }
            updatePosition()
            refreshDimensions()
        } else {
            remove(RemovalReason.DISCARDED)
        }
    }

    fun updatePosition() {
        val level = level() as? ClientLevel ?: return
        val worldPos = ownerId.grabPos(level) ?: return
        val pos = position?.divide(8.0)?.toVector3f() ?: return
        ownerId.grabSubLevel(level)?.logicalPose()?.orientation()?.transform(pos)
        setPos(worldPos.add(pos.x.toDouble(), pos.y.toDouble() - 0.5, pos.z.toDouble()))
    }

    override fun tick() {
        updatePosition()
        super.tick()
    }

    override fun interact(player: Player, hand: InteractionHand): InteractionResult {
        val level = level() as? ClientLevel ?: return InteractionResult.PASS
        val blockEntity = ownerId.grabModelPart(level) ?: return InteractionResult.PASS
        if (partId == null) return InteractionResult.PASS
        if (!blockEntity.getInteractionMapping().containsKey(partId)) return InteractionResult.PASS

        val packet = ModelPartInteractPacket(partId, ownerId, player.uuid)
        ClientPlayNetworking.send(packet)
        return InteractionResult.SUCCESS
    }

    override fun getName(): Component = displayName?.let { Component.literal(it) } ?: partId?.let { Component.literal(it) } ?: super.name

    override fun isPickable() = true

    override fun canBeHitByProjectile() = true

    override fun isInvulnerable() = true
    override fun hurt(source: DamageSource, amount: Float): Boolean {
        val entity = source.directEntity
        if (source.type().msgId == "player" && entity is Player) {
            interact(entity, InteractionHand.MAIN_HAND)
        }
        return false
    }

    override fun shouldRender(x: Double, y: Double, z: Double) = true

    override fun shouldBeSaved() = false

    override fun getDimensions(pose: Pose): EntityDimensions =
        size?.let { EntityDimensions.fixed(it.x.toFloat(), it.y.toFloat()) } ?: EntityDimensions.fixed(0.1f, 0.1f)

    companion object {
        /// Required to manually set the ID because the client assign its ID to the player and causes the player to freeze
        private val nextEntityId = AtomicInteger(-3000)
    }
}