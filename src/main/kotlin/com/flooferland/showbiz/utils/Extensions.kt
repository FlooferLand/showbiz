package com.flooferland.showbiz.utils

import com.flooferland.showbiz.Permissions
import com.flooferland.showbiz.Permissions.Companion.mayInteractAt
import com.flooferland.showbiz.items.WandItem
import dev.ryanhcode.sable.companion.math.Pose3dc
import net.fabricmc.fabric.api.networking.v1.PlayerLookup
import net.minecraft.ChatFormatting
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.component.DataComponentPatch
import net.minecraft.core.component.DataComponentType
import net.minecraft.nbt.*
import net.minecraft.network.chat.ClickEvent
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.HoverEvent
import net.minecraft.network.chat.MutableComponent
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.util.CommonColors
import net.minecraft.util.FastColor
import net.minecraft.world.InteractionHand
import net.minecraft.world.ItemInteractionResult
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.BlockItem
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.crafting.CraftingInput
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.Vec3
import net.minecraft.world.phys.shapes.Shapes
import net.minecraft.world.phys.shapes.VoxelShape
import software.bernie.geckolib.cache.`object`.BakedGeoModel
import software.bernie.geckolib.cache.`object`.GeoBone
import java.util.*
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract
import kotlin.enums.enumEntries
import kotlin.io.path.Path
import kotlin.io.path.name
import kotlin.math.roundToLong
import kotlin.reflect.KClass
import kotlin.reflect.full.companionObjectInstance
import kotlin.time.Duration
import kotlin.time.DurationUnit


@Suppress("unused")
object Extensions {
    fun ResourceLocation.blockPath(): ResourceLocation {
        return this.withPrefix("block/");
    }
    fun ResourceLocation.itemPath(): ResourceLocation {
        return this.withPrefix("item/");
    }

    /** Calls setChanged and sendBlockUpdated */
    fun BlockEntity.markDirtyNotifyAll() {
        // if (this::class.simpleName?.contains("ReelToReel") == true) println(Throwable().stackTraceToString())
        setChanged()
        level?.sendBlockUpdated(this.blockPos, blockState, blockState, Block.UPDATE_ALL)
    }

    /** Should be called in useItemOn */
    fun Block.handleViewScreen(stack: ItemStack, state: BlockState, level: Level, pos: BlockPos, player: Player, hand: InteractionHand, hitResult: BlockHitResult): ItemInteractionResult {
        if (!player.mayInteractAt(pos)) return ItemInteractionResult.FAIL
        if (player.isHolding { it.item is WandItem }) return ItemInteractionResult.FAIL
        if (stack.item is BlockItem) return ItemInteractionResult.FAIL
        if (player is ServerPlayer) player.openMenu(state.getMenuProvider(level, pos))
        return ItemInteractionResult.SUCCESS
    }

    /** Should be called in useItemOn */
    fun Block.handleEditScreen(stack: ItemStack, state: BlockState, level: Level, pos: BlockPos, player: Player, hand: InteractionHand, hitResult: BlockHitResult): ItemInteractionResult {
        if (!player.mayInteractAt(pos) || !Permissions.EditScreenAccess.testAndNotify(player)) return ItemInteractionResult.FAIL
        if (player.isHolding { it.item is WandItem }) return ItemInteractionResult.FAIL
        if (stack.item is BlockItem) return ItemInteractionResult.FAIL
        if (player is ServerPlayer) player.openMenu(state.getMenuProvider(level, pos))
        return ItemInteractionResult.SUCCESS
    }

    fun Player.setInventoryChanged() {
        inventoryMenu.broadcastChanges()
        inventory.setChanged()
    }
    fun Player.notifyPermissionError(ctx: Permissions? = null) {
        val comp = tc("message", "permission_error")
        ctx?.let { comp.append(": ").append(Component.literal(ctx.name)) }
        displayClientMessage(comp, true)
    }
    fun Player.onServerOrFalse(block: (ServerPlayer) -> Boolean): Boolean {
        return (this as? ServerPlayer)?.let(block) ?: false
    }

    @DslMarker annotation class BlockEntityApplyDsl;

    fun <T: BlockEntity> T.applyChange(updateState: Boolean = false, change: T.() -> Unit) {
        change(this)
        if (updateState) {
            markDirtyNotifyAll()
        } else {
            setChanged()
        }
    }

    //region Level
    fun Level.getEntity(uuid: UUID) = (this as? ServerLevel)?.getEntity(uuid) ?: MainClientBridge.getEntityByUuid(this, uuid)
    fun Level.getNearbyPlayers(area: AABB) = this.players().filter { area.contains(it.position()) }
    fun ServerLevel.getPlayersTracking(pos: BlockPos) = PlayerLookup.tracking(this, pos)!!
    fun ServerLevel.getPlayersTracking(entity: Entity) = PlayerLookup.tracking(entity)!!
    fun ServerLevel.getPlayersTracking(entity: BlockEntity) = PlayerLookup.tracking(entity)!!
    //endregion

    //region GeckoLib
    fun GeoBone.getChildrenFlattened(): HashSet<GeoBone> {
        val bones = hashSetOf<GeoBone>(this)
        this.childBones.forEach { bones.addAll(it.getChildrenFlattened()) }
        return bones
    }
    fun BakedGeoModel.getAllBones(): HashSet<GeoBone> {
        val bones = hashSetOf<GeoBone>()
        topLevelBones.forEach {
            bones.add(it)
            bones.addAll(it.getChildrenFlattened())
        }
        return bones
    }
    //endregion

    // region VoxelShapes (thank you Skillet!!)
    /** Rotates a north shape to any direction */
    fun VoxelShape.rotateShape(to: Direction): VoxelShape {
        val buffer = arrayOf<VoxelShape>(this, Shapes.empty())
        val times: Int = (to.get2DDataValue() - Direction.NORTH.get2DDataValue() + 4) % 4
        for (i in 0..<times) {
            buffer[0].forAllBoxes { minX: Double, minY: Double, minZ: Double, maxX: Double, maxY: Double, maxZ: Double ->
                buffer[1] = Shapes.or(buffer[1], Shapes.box(1.0f - maxZ, minY, minX, 1.0f - minZ, maxY, maxX))
            }
            buffer[0] = buffer[1]
            buffer[1] = Shapes.empty()
        }
        return buffer[0]
    }
    fun VoxelShape.generateHorizontal() = hashMapOf(
        Direction.NORTH to rotateShape(Direction.NORTH).optimize(),
        Direction.SOUTH to rotateShape(Direction.SOUTH).optimize(),
        Direction.WEST to rotateShape(Direction.WEST).optimize(),
        Direction.EAST to rotateShape(Direction.EAST).optimize()
    )
    fun MutableMap<Direction, VoxelShape>.getCachedOrRotate(to: Direction): VoxelShape {
        return getOrPut(to) { (get(Direction.NORTH) ?: Shapes.block()).rotateShape(to).optimize() }
    }
    fun VoxelShape.forAllBoxes(block: (box: AABB) -> Unit) {
        forAllBoxes { x1, y1, z1, x2, y2, z2 ->
            block(AABB(x1, y1, z1, x2, y2, z2))
        }
    }
    // endregion

    //region Compound functions, since these change for 1.21.5+
    fun CompoundTag.removeIfPresent(key: String)    = if (contains(key)) remove(key) else Unit
    fun CompoundTag.getOrNull(key: String)          = if (contains(key)) get(key) else null
    fun CompoundTag.getCompoundOrNull(key: String)  = if (contains(key)) getCompound(key) else null
    fun CompoundTag.getBooleanOrNull(key: String)   = if (contains(key)) getBoolean(key) else null
    fun CompoundTag.getByteOrNull(key: String)      = if (contains(key)) getByte(key) else null
    fun CompoundTag.getShortOrNull(key: String)     = if (contains(key)) getShort(key) else null
    fun CompoundTag.getIntOrNull(key: String)       = if (contains(key)) getInt(key) else null
    fun CompoundTag.getLongOrNull(key: String)      = if (contains(key)) getLong(key) else null
    fun CompoundTag.getFloatOrNull(key: String)     = if (contains(key)) getFloat(key) else null
    fun CompoundTag.getDoubleOrNull(key: String)    = if (contains(key)) getDouble(key) else null
    fun CompoundTag.getStringOrNull(key: String)    = if (contains(key)) getString(key) else null
    fun CompoundTag.getIntArrayOrNull(key: String)  = if (contains(key)) getIntArray(key) else null
    fun CompoundTag.getByteArrayOrNull(key: String) = if (contains(key)) getByteArray(key) else null
    fun CompoundTag.getLongArrayOrNull(key: String) = if (contains(key)) getLongArray(key) else null
    fun CompoundTag.getUUIDOrNull(key: String)      = if (contains(key)) getUUID(key) else null
    inline fun <reified E : Enum<E>> CompoundTag.getEnumOrNull(key: String): E? = getIntOrNull(key)?.let { enumEntries<E>().getOrNull(it) }
    inline fun <reified E : Enum<E>> CompoundTag.putEnum(key: String, value: E) = putInt(key, value.ordinal)

    inline fun <reified T : Tag> CompoundTag.getCollection(key: String, type: Byte): Collection<T>? {
        if (!contains(key)) return null
        val list = get(key) as? ListTag ?: return null
        return list.toList().filterIsInstance<T>()
    }
    inline fun <reified T : Tag> CompoundTag.putCollection(key: String, value: Collection<T>) {
        val list = ListTag().also { it.addAll(value) }
        put(key, list)
    }

    fun CompoundTag.putUUIDArray(key: String, array: Collection<UUID>) {
        putCollection(key, array.map { NbtUtils.createUUID(it) })
    }
    fun CompoundTag.getUUIDArray(key: String): Collection<UUID>? {
        return getCollection<IntArrayTag>(key, Tag.TAG_INT_ARRAY)?.map { NbtUtils.loadUUID(it) }
    }
    //endregion

    fun CraftingInput.getItemOrEmpty(column: Int, row: Int): ItemStack {
        if (column !in 0 until width() || row !in 0 until height()) return ItemStack.EMPTY
        return getItem(column + row * width())
    }
    fun CraftingInput.getItemOrNull(column: Int, row: Int): ItemStack? {
        val stack = getItemOrEmpty(column, row)
        return if (stack.isEmpty) null else stack
    }

    fun LivingEntity.getHeldItem(filter: (ItemStack) -> Boolean): ItemStack? =
        when {
            filter(mainHandItem) -> mainHandItem
            filter(offhandItem) -> offhandItem
            else -> null
        }
    fun Player.handItem(stack: ItemStack) = when {
        mainHandItem.isEmpty -> setItemInHand(InteractionHand.MAIN_HAND, stack)
        offhandItem.isEmpty -> setItemInHand(InteractionHand.OFF_HAND, stack)
        else -> inventory.add(stack)
    }

    //region Component (I sure love how Mojang made this type have absolutely zero useful functions on it)
    operator fun Component.plus(other: Component) = copy().append(other)!!
    operator fun Component.plus(other: String) = copy().append(other.literal)!!
    operator fun MutableComponent.plusAssign(other: Component) {
        this.append(other)
    }
    operator fun MutableComponent.plusAssign(other: String) {
        this.append(other.literal)
    }
    val MutableComponent.bold get() = withStyle(ChatFormatting.BOLD)!!
    val MutableComponent.italic get() = withStyle(ChatFormatting.ITALIC)!!
    val MutableComponent.underline get() = withStyle(ChatFormatting.UNDERLINE)!!
    val MutableComponent.reset get() = withStyle(ChatFormatting.RESET)!!
    val MutableComponent.white get() = withStyle(ChatFormatting.WHITE)!!
    val MutableComponent.black get() = withStyle(ChatFormatting.BLACK)!!
    val MutableComponent.gray get() = withStyle(ChatFormatting.GRAY)!!
    val MutableComponent.lighterGray get() = withColor(CommonColors.LIGHTER_GRAY)!!
    val MutableComponent.darkGray get() = withStyle(ChatFormatting.DARK_GRAY)!!
    val MutableComponent.red get() = withStyle(ChatFormatting.RED)!!
    val MutableComponent.green get() = withStyle(ChatFormatting.GREEN)!!
    val MutableComponent.blue get() = withStyle(ChatFormatting.BLUE)!!
    val MutableComponent.yellow get() = withStyle(ChatFormatting.YELLOW)!!
    val MutableComponent.gold get() = withStyle(ChatFormatting.GOLD)!!
    val MutableComponent.aqua get() = withStyle(ChatFormatting.AQUA)!!
    fun MutableComponent.isEmpty(): Boolean = visit { Optional.of(true) }.isEmpty
    fun MutableComponent.isNotEmpty(): Boolean = !isEmpty()
    val String.literal: MutableComponent get() {
        val text = this.replace("\t", "    ")
        return Component.literal(text).white
    }
    fun String.literalParens(): MutableComponent {
        val comp = Component.empty()!!
        var insideParen = false
        for (char in this) {
            if (char == '(') insideParen = true
            val color = if (insideParen) 0xFFCCCCCC.toInt() else 0xFFFFFFFF.toInt()
            comp += char.toString().literal.withColor(color)
            if (char == ')') insideParen = false
        }
        return comp
    }


    fun MutableComponent.hover(text: String) = hover(Component.literal(text))
    fun MutableComponent.hover(comp: Component) =
        withStyle { it.withHoverEvent(HoverEvent(HoverEvent.Action.SHOW_TEXT, comp)) }!!
    fun MutableComponent.click(action: ClickEvent.Action, value: String) =
        withStyle { it.withClickEvent(ClickEvent(action, value)) }!!

    fun MutableComponent.withLink(url: String) = withStyle {
        it.withClickEvent(ClickEvent(ClickEvent.Action.OPEN_URL, url))
            .withHoverEvent(HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("Click to open this URL in your browser")))
            .withColor(FastColor.ARGB32.color(120, 200, 255))
            .withUnderlined(true)
            .withBold(true)
    }!!
    fun MutableComponent.withTeleport(pos: BlockPos) = withStyle {
        val coords = "${pos.x} ${pos.y} ${pos.z}"
        it.withClickEvent(ClickEvent(ClickEvent.Action.RUN_COMMAND, "/tp @s $coords"))
            .withHoverEvent(HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("Click to teleport to $coords")))
            .withColor(FastColor.ARGB32.color(120, 200, 255))
            .withUnderlined(true)
            .withBold(true)
    }!!

    fun MutableComponent.asLink() = withLink(string)
    fun BlockPos.toComp() = Component.literal("$x $y $z").withTeleport(this)
    //endregion

    //region ItemStack
    fun <T> ItemStack.applyComponent(type: DataComponentType<T>, comp: T) {
        this.applyComponents(DataComponentPatch.builder().set(type, comp!!).build())
    }
    fun ItemStack.ifEmpty(block: () -> ItemStack): ItemStack {
        return if (isEmpty) block() else this
    }
    //endregion

    /** Should specify the class and not the companion */
    fun KClass<*>.forceLoad() {
        this.companionObjectInstance
        this.objectInstance
        this.sealedSubclasses.forEach { it.objectInstance ?: it.forceLoad() }
    }

    fun String.count(substring: String) = windowed(substring.length) { if (it == substring) 1 else 0 }.sum()
    fun String.getFile() = Path(this).name.ifEmpty { null }
    fun String.getFileName() = if (contains('.')) substringBeforeLast('.') else null
    fun String.getFileExtension() = if (contains('.')) substringAfterLast('.') else null
    fun String.alwaysEndsWith(suffix: String) = if (!endsWith(suffix)) this + suffix else this
    fun String.alwaysEndsWith(suffixes: Collection<String>): String {
        if (suffixes.any { this.endsWith(it) } || suffixes.isEmpty()) return this
        return this + suffixes.first()
    }
    @OptIn(ExperimentalContracts::class)
    public inline fun String.ifNotEmpty(defaultValue: () -> String): String {
        contract { callsInPlace(defaultValue, InvocationKind.AT_MOST_ONCE) }
        return if (isNotEmpty()) defaultValue() else this
    }
    fun String.isSnakeCase() =
        isNotEmpty() && split('_').all { it.isNotEmpty() && it.all { char -> (char.isLowerCase() && char.isLetter()) || char.isDigit() } }

    //region BlockPos
    fun BlockPos.toVec3() = Vec3(x.toDouble(), y.toDouble(), z.toDouble())
    //endregion

    //region Vec3
    fun Vec3.divide(factor: Double) = Vec3(x / factor, y / factor, z / factor)
    fun Vec3.voxelSnap(step: Double = 16.0) = Vec3(voxelSnap(x, step), voxelSnap(y, step), voxelSnap(z, step))
    fun Vec3.closestBlockPos() = BlockPos(x.toInt(), y.toInt(), z.toInt())
    //endregion

    //region Sable
    fun Pose3dc.transformPosition(pos: BlockPos): BlockPos {
        val transformed = transformPosition(pos.toVec3())
        return transformed.closestBlockPos()
    }
    //endregion

    // region Numbers
    fun Int.secsToTicks(): Long = this * 20L
    fun Float.secsToTicks(): Long = (this * 20).roundToLong()
    fun Double.secsToTicks(): Long = (this * 20).roundToLong()
    fun Duration.toTicks(): Long = this.toDouble(DurationUnit.SECONDS).secsToTicks()

    fun Int.bytesToFriendlySize() = this.toLong().bytesToFriendlySize()
    fun Long.bytesToFriendlySize(): String {
        val kb = 1024.0
        val mb = kb * 1024
        val gb = mb * 1024
        return when {
            this >= gb -> String.format(Locale.US, "%.2f GB", this / gb)
            this >= mb -> String.format(Locale.US, "%.2f MB", this / mb)
            this >= kb -> String.format(Locale.US, "%.2f KB", this / kb)
            else -> "$this bytes"
        }
    }

    fun Number.formatDecimal(precision: Int = 3) =
        runCatching { "%.${precision}f".format(this) }.getOrDefault(toString())

    fun Duration.toShortString() = toComponents { h, m, s, _ ->
        listOfNotNull(
            if (h > 0) "${h}h" else null,
            if (m > 0 || h > 0) "${m}m" else null,
            "${s}s"
        ).joinToString(" ")
    }

    /** Checks if a double is roughly equal to another */
    fun Double.equalApprox(other: Double, threshold: Double = 0.01): Boolean =
        this < other + threshold && this > other - threshold

    /** Checks if a float is roughly equal to another */
    fun Float.equalApprox(other: Float, threshold: Float = 0.01f): Boolean =
        this < other + threshold && this > other - threshold
    // endregion
}