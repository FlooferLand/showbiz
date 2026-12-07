package com.flooferland.showbiz.entities

import com.flooferland.showbiz.Permissions
import com.flooferland.showbiz.Permissions.Companion.mayInteractWith
import com.flooferland.showbiz.ServerPackets
import com.flooferland.showbiz.components.FloodlightComponent
import com.flooferland.showbiz.entities.base.BasePropEntity
import com.flooferland.showbiz.menus.FloodlightEditMenu
import com.flooferland.showbiz.network.packets.editscreen.FloodlightEditPacket
import com.flooferland.showbiz.registry.ModComponents
import com.flooferland.showbiz.registry.ModItems
import com.flooferland.showbiz.registry.ModLivingEntities
import com.flooferland.showbiz.types.EditScreenMenu
import com.flooferland.showbiz.types.EditScreenOwner
import com.flooferland.showbiz.types.OwnerId
import com.flooferland.showbiz.types.connection.ConnectionManager
import com.flooferland.showbiz.types.connection.IConnectable
import com.flooferland.showbiz.types.connection.PortDirection
import com.flooferland.showbiz.types.connection.data.PackedShowData
import com.flooferland.showbiz.types.light.ILightEmitter
import com.flooferland.showbiz.types.light.LightManager
import com.flooferland.showbiz.types.light.LightUpdateContext
import com.flooferland.showbiz.types.light.SpotLight
import com.flooferland.showbiz.types.math.Color4
import com.flooferland.showbiz.types.stackplace.IStackEntityPreview
import com.flooferland.showbiz.utils.Extensions.getBooleanOrNull
import com.flooferland.showbiz.utils.Extensions.getCompoundOrNull
import com.flooferland.showbiz.utils.Extensions.getDoubleOrNull
import com.flooferland.showbiz.utils.Extensions.getFloatOrNull
import com.flooferland.showbiz.utils.Extensions.getIntOrNull
import com.flooferland.showbiz.utils.Extensions.getLongOrNull
import com.flooferland.showbiz.utils.lerp
import com.flooferland.showbiz.utils.roundDegrees
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.nbt.CompoundTag
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.EntityDimensions
import net.minecraft.world.entity.Pose
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.entity.player.Player
import net.minecraft.world.inventory.AbstractContainerMenu
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.redstone.Redstone
import net.minecraft.world.phys.Vec3
import software.bernie.geckolib.animatable.GeoEntity
import software.bernie.geckolib.animation.AnimatableManager
import software.bernie.geckolib.util.GeckoLibUtil

// TODO: The connection/entity syncing logic is shared between both BotEntity and FloodlightEntity, should prob unify them somehow

class FloodlightEntity(level: Level, comp: FloodlightComponent) : BasePropEntity(ModLivingEntities.Floodlight.type, level), GeoEntity, IConnectable, ILightEmitter, IStackEntityPreview, EditScreenOwner<FloodlightEditPacket> {
    constructor(level: Level) : this(level, FloodlightComponent()) {}
    val cache = GeckoLibUtil.createInstanceCache(this)!!
    override fun getAnimatableInstanceCache() = cache
    override fun registerControllers(controllers: AnimatableManager.ControllerRegistrar?) = Unit

    override val connectionManager = ConnectionManager(this)
    val show = connectionManager.port("show", PackedShowData(), PortDirection.In, autoUseReceived = false) { show ->
        lit = bitFilter.chartHasBit(show.mapping) { show.signal.frameHas(it) }
        if (!level().isClientSide) updatePersistentData { it.putBoolean("lit", lit) }
    }

    override val lightManager = LightManager(this)
    val light = lightManager.add(SpotLight())

    val isLit: Boolean get() = lit || redstoneSignal > 0
    var clientValue: Float = 0f  // Used for smoothing on the client
    var redstoneSignal: Int = 0
    var supportAbove = false
    var supportBelow = false

    // Useful for keeping the same position even if the entity dimensions/model are adjusted later in mod dev
    // This helds exactly where the user originally placed the light via its item
    var supportBlock: BlockPos? = null
    var supportBlockLoc: Vec3? = null

    override var menuData = EditScreenMenu.EditScreenBuf(OwnerId.ofEntity(this))
    val bitFilter = comp.bitFilter.clone()
    var angle = comp.angle
    var shadows: Boolean = comp.shadows
    var color: Int = comp.color
    var brightness: Float = 1.0f
    var turn = comp.turn.copy()

    private var lit: Boolean = false
    var clientStartPos = Vec3.ZERO!!
    var clientEndPos = Vec3.ZERO!!

    init {
        refreshDimensions()
        updatePersistentData { addAdditionalSaveData(it) }
    }

    fun updateState() {
        val level = level() ?: return
        supportAbove = Block.canSupportCenter(level, blockPosition().above(), Direction.DOWN)
        supportBelow = Block.canSupportCenter(level, blockPosition().below(), Direction.UP)

        val supportingBlock = supportBlock ?: blockPosition().above()
        if (supportAbove) {
            redstoneSignal = level.getSignal(supportingBlock, Direction.DOWN).coerceIn(Redstone.SIGNAL_MIN, Redstone.SIGNAL_MAX)
        } else if (supportBelow) {
            redstoneSignal = level.getSignal(supportingBlock, Direction.UP).coerceIn(Redstone.SIGNAL_MIN, Redstone.SIGNAL_MAX)
        }
    }

    fun setFloodPos(x: Double, y: Double, z: Double) {
        setPos(x, y - 0.05, z)
    }

    override fun setLevel(level: Level) {
        super.setLevel(level)
        updateState()
    }

    override fun tick() {
        super.tick()
        updateState()

        // Making sure the top of the collision box is always at the bottom of the support
        val supportBlock = supportBlock ?: return
        if (supportAbove && level().gameTime % 20 == 0L) {
            var x = x
            val y = supportBlock.y - boundingBox.ysize
            var z = z
            supportBlockLoc?.let { supportBlockLoc ->
                x = supportBlockLoc.x
                z = supportBlockLoc.z
            }
            setFloodPos(x, y, z)
        }
    }

    override fun tickPreview() {
        updateState()
        setFloodPos(x, y, z)
    }

    override fun clientUpdateLights(ctx: LightUpdateContext, delta: Float) {
        val power = if (redstoneSignal > Redstone.SIGNAL_NONE) redstoneSignal / Redstone.SIGNAL_MAX.toFloat() else 1f

        val target = (if (isLit) power else 0f) * brightness
        val fadingOut = target < clientValue
        val speed = 0.3f - (if (fadingOut) 0.03f else 0.0f)
        clientValue = lerp(clientValue, target, speed * delta)
        clientValue = clientValue.coerceIn(if (isLit) 0.1f else 0f, 1f)

        val localPos = clientEndPos.subtract(ctx.pos).toVector3f()
        val localDir = clientEndPos.subtract(clientStartPos).toVector3f().normalize()
        ctx.ownerId.grabSubLevel(ctx.level)?.logicalPose()?.orientation()?.let { orientation ->
            orientation.transformInverse(localPos)
            orientation.transformInverse(localDir)
        }

        light?.range = 25f
        light?.angle = angle
        light?.shadows = shadows
        light?.intensity = clientValue
        light?.color = Color4.fromPacked(color)
        light?.localPos = Vec3(localPos)
        light?.dir = Vec3(localDir)
    }

    override fun getDefaultDimensions(pose: Pose): EntityDimensions =
        EntityDimensions.fixed(0.3f, 0.3f)

    override fun makeItem() = ItemStack(ModItems.Floodlight.item).also {
        it.set(ModComponents.Floodlight.type, FloodlightComponent.from(this))
    }

    // region | LivingEntity stuff
    override fun getXRot() = 0f
    override fun getMaxHeadRotationRelativeToBody() = 0f
    // endregion

    override fun interact(player: Player, hand: InteractionHand): InteractionResult? {
        if (!player.mayInteractWith(this)) return InteractionResult.FAIL

        // Grabbing the floodlight
        if (player.isCrouching) return grab(player)

        // Opening up the edit screen
        if (Permissions.EditScreenAccess.test(player)) {
            val id = OwnerId.ofLight(this)
            if (id != null) player.openMenu(this)
            return InteractionResult.SUCCESS
        }
        return InteractionResult.FAIL
    }

    override fun createMenu(containerId: Int, inventory: Inventory, player: Player): AbstractContainerMenu? {
        val player = player as? ServerPlayer ?: return null
        return FloodlightEditMenu(containerId, getScreenOpeningData(player))
    }
    override fun getScreenOpeningData(player: ServerPlayer) =
        FloodlightEditPacket(EditScreenMenu.EditScreenBuf(OwnerId.ofEntity(this)), bitFilter, turn, angle, shadows, color, brightness)

    fun applyPacket(packet: FloodlightEditPacket) {
        menuData = packet.base
        bitFilter.set(packet.bitFilter)
        turn = packet.turn
        angle = packet.angle
        color = packet.color
        brightness = packet.brightness
        shadows = packet.shadows
        updateYaw(turn.x)
        updatePersistentData { addAdditionalSaveData(it) }
    }

    override fun connectionChanged() {
        if (!level().isClientSide) updatePersistentData { connectionManager.save(it) }
    }

    override fun addAdditionalSaveData(tag: CompoundTag) {
        bitFilter.save(tag, "bit_filter")
        tag.putBoolean("lit", lit)
        tag.putBoolean("shadows", shadows)
        tag.putFloat("turn_x", turn.x)
        tag.putFloat("turn_y", turn.y)
        tag.putFloat("angle", angle)
        tag.putFloat("brightness", brightness)
        tag.putInt("color", color)

        supportBlock?.let { tag.putLong("support_block", it.asLong()) }
        supportBlockLoc?.let {
            tag.put("support_location", CompoundTag().also { tag ->
                tag.putDouble("x", it.x)
                tag.putDouble("y", it.y)
                tag.putDouble("z", it.z)
            })
        }

        // Stuff that can be recalculated if its lost
        tag.putInt("redstone_signal", redstoneSignal)
        tag.putBoolean("support_above", supportAbove)
        tag.putBoolean("support_below", supportBelow)

        super.addAdditionalSaveData(tag)
        connectionManager.save(tag)
    }
    override fun readAdditionalSaveData(tag: CompoundTag) {
        bitFilter.load(tag, "bit_filter")
        tag.getBooleanOrNull("lit")?.let { lit = it }
        tag.getBooleanOrNull("shadows")?.let { shadows = it }
        tag.getFloatOrNull("turn_x")?.let { turn.x = it }
        tag.getFloatOrNull("turn_y")?.let { turn.y = it }
        tag.getFloatOrNull("angle")?.let { angle = it }
        tag.getFloatOrNull("brightness")?.let { brightness = it }
        tag.getIntOrNull("color")?.let { color = it }

        tag.getLongOrNull("support_block")?.let { supportBlock = BlockPos.of(it) }
        tag.getCompoundOrNull("support_location")?.let { tag ->
            val x = tag.getDoubleOrNull("x")
            val y = tag.getDoubleOrNull("y")
            val z = tag.getDoubleOrNull("z")
            if (x != null && y != null && z != null) {
                supportBlockLoc = Vec3(x, y, z)
            }
        }

        // Stuff that can be recalculated if its lost
        tag.getIntOrNull("redstone_signal")?.let { redstoneSignal = it }
        tag.getBooleanOrNull("support_above")?.let { supportAbove = it }
        tag.getBooleanOrNull("support_below")?.let { supportBelow = it }

        super.readAdditionalSaveData(tag)
        connectionManager.load(tag)
    }

    fun updateYaw(yaw: Float) {
        val yaw = roundDegrees(yaw)
        turn.x = yaw
        yRot = yaw
        yRotO = yaw
        yHeadRot = yaw
        yHeadRotO = yaw
        yBodyRot = yaw
        yBodyRotO = yaw
    }

    companion object {
        init {
            ServerPackets.listen(FloodlightEditPacket.type) { packet, context ->
                val player = context.player() ?: return@listen
                val entity = (packet.base.id as? OwnerId.EntityId)?.grabEntity(player.serverLevel()) as? FloodlightEntity ?: return@listen
                entity.applyPacket(packet)
            }
        }
    }
}