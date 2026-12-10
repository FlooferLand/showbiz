package com.flooferland.showbiz.types

import com.flooferland.showbiz.types.collidepart.ICollidePartInteractable
import com.flooferland.showbiz.types.connection.IConnectable
import com.flooferland.showbiz.types.light.ILightEmitter
import com.flooferland.showbiz.types.modelpart.IModelPartInteractable
import com.flooferland.showbiz.utils.Extensions.getEntity
import com.flooferland.showbiz.utils.Extensions.transformPosition
import com.mojang.datafixers.util.Either
import com.mojang.serialization.Codec
import dev.ryanhcode.sable.companion.SableCompanion
import dev.ryanhcode.sable.companion.SubLevelAccess
import net.minecraft.core.BlockPos
import net.minecraft.core.UUIDUtil
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.codec.StreamCodec
import net.minecraft.world.entity.Entity
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.phys.Vec3
import java.util.*

/**
 * General class that can store either a block position or an entity UUID.
 * Should maintain compatibility with Sable as much as possible for Create Aeronautics.
 */
sealed class OwnerId() {
    /** Identifier unique to this [OwnerId] */
    abstract fun grabId(): Long
    abstract fun grabSubLevel(level: Level): SubLevelAccess?
    abstract fun grabConnectable(level: Level): IConnectable?
    abstract fun grabLightEmitter(level: Level): ILightEmitter?
    abstract fun grabModelPart(level: Level): IModelPartInteractable?
    abstract fun grabBlockPos(level: Level): BlockPos?
    abstract fun grabPos(level: Level): Vec3?
    abstract fun isLoaded(level: Level): Boolean
    abstract fun isRemoved(level: Level): Boolean

    fun asBlock(level: Level): BlockId? = this as? BlockId
    fun asEntity(level: Level): EntityId? = this as? EntityId

    // TODO: Bot entities when being loaded in for some reason lose connection
    abstract fun isRemovedEntityWorkaround(level: Level): Boolean

    protected fun sableTransform(level: Level, pos: Vec3): Vec3 {
        val access = grabSubLevel(level) ?: return pos
        return access.logicalPose().transformPosition(pos)
    }
    protected fun sableTransform(level: Level, pos: BlockPos): BlockPos {
        val access = grabSubLevel(level) ?: return pos
        return access.logicalPose().transformPosition(pos)
    }

    // Block
    data class BlockId(val blockPos: BlockPos) : OwnerId() {
        // Sable modifies how Minecraft internally handles positions so it's fine to use block positions for IDs
        // (Sable positions start at like 10000 on the X and Y)
        override fun grabId() = blockPos.asLong()

        // TODO: For some reason getSubLevel returns false for staged bots?
        override fun grabSubLevel(level: Level): SubLevelAccess? =
            SableCompanion.INSTANCE.getContaining(level, blockPos)
        override fun grabConnectable(level: Level) =
            if (level.isLoaded(blockPos)) level.getBlockEntity(blockPos) as? IConnectable else null
        override fun grabLightEmitter(level: Level) =
            if (level.isLoaded(blockPos)) level.getBlockEntity(blockPos) as? ILightEmitter else null
        override fun grabModelPart(level: Level) =
            if (level.isLoaded(blockPos)) level.getBlockEntity(blockPos) as? IModelPartInteractable else null
        override fun grabBlockPos(level: Level): BlockPos =
            sableTransform(level, blockPos)
        override fun grabPos(level: Level): Vec3 =
            sableTransform(level, blockPos.center)
        override fun isLoaded(level: Level): Boolean = grabBlockPos(level).let { level.isLoaded(it) }
        override fun isRemoved(level: Level): Boolean = level.getBlockEntity(blockPos)?.isRemoved ?: true
        override fun isRemovedEntityWorkaround(level: Level) = isLoaded(level) && isRemoved(level)
        fun grabBlockState(level: Level): BlockState = level.getBlockState(blockPos)
        fun grabBlockEntity(level: Level) = level.getBlockEntity(blockPos)
    }

    // Entity
    class EntityId(val entityUuid: UUID, var entityLocalId: Int? = null) : OwnerId() {
        override fun grabId() = entityUuid.mostSignificantBits
        override fun grabSubLevel(level: Level): SubLevelAccess? =
            SableCompanion.INSTANCE.getContaining(grabEntity(level) ?: return null)
        override fun grabConnectable(level: Level) = grabEntity(level) as? IConnectable
        override fun grabLightEmitter(level: Level) = grabEntity(level) as? ILightEmitter
        override fun grabModelPart(level: Level) = grabEntity(level) as? IModelPartInteractable
        override fun grabBlockPos(level: Level): BlockPos? {
            val pos = grabEntity(level)?.blockPosition() ?: return null
            return sableTransform(level, pos)
        }
        override fun grabPos(level: Level): Vec3? {
            val pos = grabEntity(level)?.position() ?: return null
            return sableTransform(level, pos)
        }
        override fun isLoaded(level: Level) = true  // TODO: Should figure out if the entity is loaded or not
        override fun isRemoved(level: Level): Boolean = grabEntity(level)?.isRemoved ?: true
        override fun isRemovedEntityWorkaround(level: Level) = grabEntity(level)?.isRemoved ?: false
        fun grabEntity(level: Level): Entity? {
            val id = entityLocalId
            val localEntity = if (id != null && level.isClientSide) level.getEntity(id) else null
            return localEntity ?: level.getEntity(entityUuid)?.also { entityLocalId = it.id }
        }

        override fun equals(other: Any?) = other is EntityId && entityUuid == other.entityUuid
        override fun hashCode() = entityUuid.hashCode()
    }

    override fun hashCode() = Objects.hash(grabId())
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is OwnerId) return false
        return grabId() == other.grabId()
    }

    fun matches(connectable: IConnectable) =
        of(connectable)?.let { it == this } ?: false

    fun encode(buf: FriendlyByteBuf) {
        when (this) {
            is BlockId -> {
                buf.writeBoolean(true)
                buf.writeBlockPos(blockPos)
            }
            is EntityId -> {
                buf.writeBoolean(false)
                buf.writeUUID(entityUuid)
                buf.writeBoolean(entityLocalId != null)
                entityLocalId?.let { buf.writeInt(it) }
            }
        }
    }

    companion object {
        fun decode(buf: FriendlyByteBuf): OwnerId =
            if (buf.readBoolean()) {
                BlockId(buf.readBlockPos())
            } else {
                val uuid = buf.readUUID()
                val id = if (buf.readBoolean()) buf.readInt() else null
                EntityId(uuid, id)
            }

        private fun ofAny(thing: Any) = when (thing) {
            is BlockEntity -> OwnerId.of(thing.blockPos)
            is Entity -> OwnerId.of(thing.uuid, thing.id)
            else -> null
        }
        fun of(connectable: IConnectable) = ofAny(connectable)
        fun ofPart(part: ICollidePartInteractable) = ofAny(part)
        fun ofLight(lightEmitter: ILightEmitter) = ofAny(lightEmitter)
        fun ofEntity(entity: Entity) = of(entity.uuid, if (entity.level().isClientSide) entity.id else null)
        fun ofEntity(entity: BlockEntity) = of(entity.blockPos)
        fun of(pos: BlockPos) = BlockId(pos)
        fun of(uuid: UUID, id: Int? = null) = EntityId(uuid, id)

        val CODEC: Codec<OwnerId> = Codec.either(
            BlockPos.CODEC.fieldOf("block").codec(),
            UUIDUtil.CODEC.fieldOf("entity").codec()
        ).xmap({ either ->
            either.map(
                { BlockId(it) },
                { EntityId(it) }
            )
        }, { id ->
            when (id) {
                is BlockId -> Either.left(id.blockPos)
                is EntityId -> Either.right(id.entityUuid)
            }
        })

        val STREAM_CODEC = StreamCodec.of<FriendlyByteBuf, OwnerId>(
            { buf, id -> id.encode(buf) },
            { buf -> decode(buf) },
        )!!
    }
}