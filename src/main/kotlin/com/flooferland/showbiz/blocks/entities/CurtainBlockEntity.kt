package com.flooferland.showbiz.blocks.entities

import com.flooferland.showbiz.blocks.CurtainBlock
import com.flooferland.showbiz.blocks.CurtainShadowBlock
import com.flooferland.showbiz.registry.ModBlocks
import com.flooferland.showbiz.types.connection.ConnectionManager
import com.flooferland.showbiz.types.connection.IConnectable
import com.flooferland.showbiz.types.connection.PortDirection
import com.flooferland.showbiz.types.connection.data.PackedControlData
import com.flooferland.showbiz.utils.Extensions.applyChange
import com.flooferland.showbiz.utils.Extensions.getBooleanOrNull
import com.flooferland.showbiz.utils.Extensions.getFloatOrNull
import com.flooferland.showbiz.utils.Extensions.getIntOrNull
import com.flooferland.showbiz.utils.Sounds
import com.flooferland.showbiz.utils.lerp
import com.flooferland.showbiz.utils.voxelSnap
import net.minecraft.ChatFormatting
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.HolderLookup
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket
import net.minecraft.server.level.ServerLevel
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.util.FastColor
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import net.minecraft.world.phys.shapes.BooleanOp
import net.minecraft.world.phys.shapes.Shapes
import net.minecraft.world.phys.shapes.VoxelShape
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

class CurtainBlockEntity(pos: BlockPos, blockState: BlockState) : BlockEntity(ModBlocks.CurtainBlock.entityType!!, pos, blockState), IConnectable {
    override val connectionManager = ConnectionManager(this)

    val control = connectionManager.port("control", PackedControlData(), PortDirection.In) {
        val (open, speed) = it.readCurtain() ?: return@port
        if (open == null || open != isOpen) {
            for (pos in connectedCurtains) {
                val curtain = level?.getBlockEntity(pos) as? CurtainBlockEntity ?: continue
                curtain.applyChange(true) { curtain.speed = speed }
            }
            applyChange(true) { setCurtains(open ?: isOpen) }
        }
    }

    var speed: Float = DEFAULT_BLOCK_SPEED
    var color: Int = 0xffffff
    var group: Int = 0
    var openAmount: Float = 1f
    var isOpen: Boolean = true
        public get
        private set

    // Client
    var clientPlayerRaise = 0.0
    var clientAnimRaise = 0.0

    // Server
    var connectedCurtains: MutableSet<BlockPos> = ConcurrentHashMap.newKeySet()
    var centerCurtain: BlockPos? = null

    val groupMax = 4
    fun getGroupColor(): Int = when (group) {
        1 -> ChatFormatting.AQUA.color!!
        2 -> ChatFormatting.RED.color!!
        3 -> ChatFormatting.GREEN.color!!
        4 -> ChatFormatting.GOLD.color!!
        else -> ChatFormatting.WHITE.color!!
    }.let { FastColor.ARGB32.opaque(it) }

    fun setOpenInstant(isOpen: Boolean) {
        this.isOpen = isOpen
        this.openAmount = if (isOpen) 1f else 0f
    }

    fun closeCurtains() = setCurtains(false)
    fun openCurtains() = setCurtains(true)
    fun setCurtains(isOpen: Boolean) {
        val level = level as? ServerLevel ?: return
        applyChange(true) {
            this.isOpen = isOpen
        }

        // Searching for other curtain rails
        val rails = findConnectedCurtains()
        var playSound = false
        for (pos in rails) {
            val entity = level.getBlockEntity(pos) as? CurtainBlockEntity ?: continue
            entity.applyChange(true) {
                if (entity.isOpen != isOpen) {
                    entity.isOpen = isOpen
                    playSound = true
                }
                val length = entity.findLength()
                for (y in 1..length.roundToInt()) {
                    val pos = entity.blockPos.offset(0, -y, 0)
                    val state = level.getBlockState(pos) ?: Blocks.AIR.defaultBlockState()
                    if (isOpen) {  // Should open
                        if (state.block is CurtainShadowBlock)
                            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState())
                    } else {  // Should close
                        if (state.isAir && state.canBeReplaced() && !state.canOcclude() && y < length)
                            level.setBlockAndUpdate(pos, ModBlocks.CurtainBlockShadow.block.defaultBlockState())
                    }
                }
            }
        }

        // Finding the center curtain
        val center = findCenter(rails) ?: blockPos

        // Sounds
        if (playSound) Sounds.block(level, center).play(SoundEvents.WOOL_HIT, SoundSource.BLOCKS)
    }

    fun findConnectedCurtains(ignoreGroups: Boolean = false, updateCache: Boolean = true): Set<BlockPos> {
        val level = level ?: return emptySet()
        val connected = mutableSetOf<BlockPos>()
        val queue = ArrayDeque<BlockPos>()
        queue.add(blockPos)

        var callCounter = 0
        while (queue.isNotEmpty() && callCounter < 30) {
            callCounter += 1
            val current = queue.removeFirstOrNull() ?: continue
            if (!connected.add(current)) continue
            for (x in -1..1) {
                for (z in -1..1) {
                    val pos = current.offset(x, 0, z)
                    val curtain = level.getBlockEntity(pos) as? CurtainBlockEntity
                    val validCurtain = (!ignoreGroups && curtain?.group == group) || (ignoreGroups && curtain != null)
                    if (validCurtain && !connected.contains(pos)) {
                        queue.add(pos)
                    }
                }
            }
        }

        if (updateCache) {
            connectedCurtains.clear()
            connectedCurtains.addAll(connected)
        }
        return connected
    }

    fun findCenter(rails: Set<BlockPos>) = rails.minByOrNull { pos ->
        rails.sumOf { otherPos -> pos.distSqr(otherPos) }
    }.also { centerCurtain = it }

    fun findLength(): Double {
        val level = level ?: return 0.0
        for (y in 1..MAX_LENGTH) {
            val below = blockPos.below(y)
            val state = level.getBlockState(below)
            if (state.block is CurtainBlock || state.block is CurtainShadowBlock) continue
            val collisionShape = state.getCollisionShape(level, below)
            if (!collisionShape.isEmpty) {
                return (y + 1).toDouble() - collisionShape.max(Direction.Axis.Y) - 0.4
            }
        }
        return MAX_LENGTH.toDouble()
    }

    fun getOpenDistance(pos: BlockPos, center: BlockPos): Double {
        val dx = (pos.x - center.x).toDouble()
        val dz = (pos.z - center.z).toDouble()
        return sqrt(dx * dx + dz * dz)
    }

    // This is very scuffed
    fun getCulled(): Set<Direction> {
        val set = mutableSetOf<Direction>()
        for (dir in arrayOf(Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST)) {
            val pos = blockPos.relative(dir)
            val neighbourState = level?.getBlockState(pos) ?: continue
            if (neighbourState != blockState) continue

            val neighbour = level?.getBlockEntity(pos) as? CurtainBlockEntity ?: break
            if (neighbour.group != group) continue
            if (neighbour.findLength() < findLength()) continue

            val neighbourRaise = neighbour.clientAnimRaise + neighbour.clientPlayerRaise
            val raise = clientAnimRaise + clientPlayerRaise
            if (abs(neighbourRaise - raise) > 0.01 && neighbourRaise > raise) continue
            set += dir
        }
        return set
    }

    fun connectsTo(dir: Direction): Boolean {
        val level = level ?: return false

        val pos = blockPos.relative(dir)
        val state = level.getBlockState(pos) ?: return false
        val neighbour = level.getBlockEntity(pos) as? CurtainBlockEntity
        if (neighbour != null) {
            if (neighbour.group != group) return false
            return true
        } else if (state.isCollisionShapeFullBlock(level, pos)) {
            return true
        }
        return false
    }

    fun getAttached(): Map<Direction, CurtainBlockEntity?> {
        val set = mutableMapOf<Direction, CurtainBlockEntity?>()
        for (dir in arrayOf(Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST)) {
            val pos = blockPos.relative(dir)
            if (connectsTo(dir)) {
                set[dir] = level?.getBlockEntity(pos) as? CurtainBlockEntity
            }
        }
        return set
    }

    fun getRenderShape(): VoxelShape {
        var shape = Shapes.empty()
        val length = findLength()
        val neighbours = getAttached()
        val size = 0.1
        val topPad = 0.1
        if (neighbours.isEmpty()) {
            val height = 1.0 - topPad
            val box = AABB.ofSize(Vec3(0.5, 1.0 - topPad - (height / 2), 0.5), size, height, size)
            return Shapes.create(box)
        }
        for ((neighbourDir, neighbour) in neighbours) {
            val centerPos = Vec3(0.5, 1.0 - topPad, 0.5)

            val rails: Set<BlockPos> = neighbour?.connectedCurtains ?: connectedCurtains
            val center = neighbour?.centerCurtain
            var maxDist = 1.0
            if (center != null) {
                maxDist = rails.maxOfOrNull { getOpenDistance(it, center) } ?: 1.0
            }

            val ignoreCenter = 0.6
            val dist = if (center != null) lerp(getOpenDistance(blockPos, center), getOpenDistance(neighbour.blockPos, center), 0.2) else 0.0
            val openDistance = (dist - ignoreCenter).coerceAtLeast(0.0)
            val openProgress = ((openAmount * (maxDist + 2.0) - openDistance) / 2.0)
                .coerceIn(0.0, 1.0)

            val openAnimation = voxelSnap(length * openProgress, step = 4.0)
            clientAnimRaise = voxelSnap(clientPlayerRaise) + openAnimation

            val neighbourDir = neighbourDir.step().mul(1.0f - (size.toFloat() * 0.1f))
            val y = voxelSnap(-length + clientAnimRaise).coerceAtMost(-0.8)
            val aabb = AABB.ofSize(centerPos, size, size, size)
                .expandTowards(neighbourDir.x / 2.2, y + topPad, neighbourDir.z / 2.2)
            shape = Shapes.joinUnoptimized(shape, Shapes.create(aabb), BooleanOp.OR)
        }
        return shape
    }

    fun getBounds(): AABB {
        val length = findLength() - 1.5
        return AABB.ofSize(Vec3.ZERO, 1.0, 1.0, 1.0).expandTowards(0.0, -length, 0.0)
    }

    fun getStep(): Float {
        val center = findCenter(findConnectedCurtains()) ?: return 0f
        val blocksPerTick = speed / 20f
        val maxDist = connectedCurtains.maxOf { maxOf(abs(it.x - center.x), abs(it.y - center.y), abs(it.z - center.z)) }
        return if (maxDist > 0) blocksPerTick / maxDist else blocksPerTick
    }

    fun tick() {
        val level = level ?: return
        if (level !is ServerLevel) {
            // Caches stuff for rendering
            findCenter(findConnectedCurtains())
            return
        }

        val moving = if (isOpen) openAmount < 1.0f else openAmount > 0.0f
        if (moving) updateTick(level)
    }

    fun updateTick(level: ServerLevel) {
        val step = getStep()
        applyChange(true) {
            openAmount = (openAmount + if (isOpen) step else -step).coerceIn(0f, 1f)
        }
    }

    override fun loadAdditional(tag: CompoundTag, registries: HolderLookup.Provider) {
        connectionManager.load(tag)
        tag.getFloatOrNull("open_amount")?.let { openAmount = it }
        tag.getFloatOrNull("speed")?.let { speed = it }
        tag.getBooleanOrNull("is_open")?.let { isOpen = it }
        tag.getIntOrNull("color")?.let { color = it }
        tag.getIntOrNull("group")?.let { group = it }
    }

    override fun saveAdditional(tag: CompoundTag, registries: HolderLookup.Provider) {
        connectionManager.save(tag)
        tag.putFloat("open_amount", openAmount)
        tag.putFloat("speed", speed)
        tag.putBoolean("is_open", isOpen)
        tag.putInt("color", color)
        tag.putInt("group", group)
    }

    override fun getUpdateTag(registries: HolderLookup.Provider): CompoundTag {
        val tag = super.getUpdateTag(registries)
        saveAdditional(tag, registries)
        return tag
    }

    override fun getUpdatePacket() = ClientboundBlockEntityDataPacket.create(this)!!

    companion object {
        const val MAX_LENGTH: Int = 5
        const val DEFAULT_BLOCK_SPEED: Float = 0.8f
    }
}