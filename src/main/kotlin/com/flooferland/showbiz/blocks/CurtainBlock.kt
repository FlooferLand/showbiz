package com.flooferland.showbiz.blocks

import com.flooferland.showbiz.Permissions.Companion.mayInteractAt
import com.flooferland.showbiz.Permissions.Companion.mayInteractWith
import com.flooferland.showbiz.blocks.entities.CurtainBlockEntity
import com.flooferland.showbiz.items.WandItem
import com.flooferland.showbiz.registry.ModBlocks
import com.flooferland.showbiz.utils.Extensions.applyChange
import com.flooferland.showbiz.utils.Sounds
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerLevel
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.ItemInteractionResult
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.DyeItem
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.context.BlockPlaceContext
import net.minecraft.world.level.BlockGetter
import net.minecraft.world.level.Level
import net.minecraft.world.level.LevelAccessor
import net.minecraft.world.level.block.BaseEntityBlock
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.RenderShape
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.entity.BlockEntityTicker
import net.minecraft.world.level.block.entity.BlockEntityType
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.StateDefinition
import net.minecraft.world.level.block.state.properties.BlockStateProperties
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.Vec3
import net.minecraft.world.phys.shapes.BooleanOp
import net.minecraft.world.phys.shapes.CollisionContext
import net.minecraft.world.phys.shapes.Shapes
import net.minecraft.world.phys.shapes.VoxelShape

class CurtainBlock(props: Properties) : BaseEntityBlock(props) {
    val codec = simpleCodec(::CurtainBlock)!!
    override fun codec() = codec

    init {
        registerDefaultState(
            stateDefinition.any()
                .setValue(NORTH, false)
                .setValue(EAST, false)
                .setValue(SOUTH, false)
                .setValue(WEST, false)
        )
    }

    override fun getRenderShape(state: BlockState): RenderShape = RenderShape.MODEL
    override fun newBlockEntity(pos: BlockPos, state: BlockState) =
        ModBlocks.CurtainBlock.entityType!!.create(pos, state)!!

    public override fun useItemOn(stack: ItemStack, state: BlockState, level: Level, pos: BlockPos, player: Player, hand: InteractionHand, hitResult: BlockHitResult): ItemInteractionResult {
        if (stack.item is DyeItem && player.mayInteractAt(pos)) {
            val blockEntity = level.getBlockEntity(pos) as? CurtainBlockEntity
            val color = (stack.item as DyeItem).dyeColor
            blockEntity?.applyChange(true) {
                blockEntity.color = color.textureDiffuseColor
            }
            Sounds.serverPlayer(player).play(SoundEvents.DYE_USE)
            return ItemInteractionResult.SUCCESS
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION
    }

    public override fun useWithoutItem(state: BlockState, level: Level, pos: BlockPos, player: Player, hitResult: BlockHitResult): InteractionResult {
        val entity = level.getBlockEntity(pos) as? CurtainBlockEntity ?: return InteractionResult.FAIL
        if (!player.mayInteractWith(entity)) return InteractionResult.FAIL
        if (player.isHolding { it.item is WandItem }) return InteractionResult.FAIL

        if (player.isCrouching) {
            val modifier = if ((hitResult.location.y - pos.y) < 0.8) -1 else 1
            var groupSet = entity.group + modifier
            if (groupSet > entity.groupMax) {
                groupSet = 0
            } else if (groupSet < 0) {
                groupSet = entity.groupMax
            }
            groupSet = groupSet.coerceIn(0, entity.groupMax)
            if (entity.group != groupSet) {
                entity.applyChange(true) { group = groupSet }
            }
            Sounds.serverPlayer(player).click()
            player.displayClientMessage(Component.literal("[-] interact down, [+] interact up"), true)
        } else if (level is ServerLevel) {
            entity.setCurtains(!entity.isOpen)
        }
        level.setBlockAndUpdate(pos, getUpdatedState(level, pos, state))
        return InteractionResult.SUCCESS
    }

    override fun <T : BlockEntity?> getTicker(level: Level, state: BlockState, type: BlockEntityType<T>): BlockEntityTicker<T>? =
        BlockEntityTicker { _, _, _, entity -> (entity as? CurtainBlockEntity)?.tick() }

    override fun hasDynamicShape() = true
    override fun getCollisionShape(state: BlockState, level: BlockGetter, pos: BlockPos, context: CollisionContext): VoxelShape {
        val entity = level.getBlockEntity(pos) as? CurtainBlockEntity
        return Shapes.join(entity?.getRenderShape() ?: Shapes.block(), Shapes.block(), BooleanOp.AND)
    }
    override fun getShape(state: BlockState, level: BlockGetter, pos: BlockPos, context: CollisionContext): VoxelShape {
        val block = getCollisionShape(state, level, pos, CollisionContext.empty())
        val top = AABB.ofSize(Vec3(0.5, 1.0, 0.5), 0.3, 0.0, 0.3).expandTowards(0.0, -0.4, 0.0)
        return Shapes.join(block, Shapes.create(top), BooleanOp.OR)
    }

    override fun createBlockStateDefinition(builder: StateDefinition.Builder<Block, BlockState>) {
        super.createBlockStateDefinition(builder)
        builder.add(NORTH, EAST, SOUTH, WEST)
    }
    override fun getStateForPlacement(context: BlockPlaceContext): BlockState? {
        val level = context.getLevel()
        val pos = context.getClickedPos()
        return getUpdatedState(level, pos, defaultBlockState())
    }

    override fun onPlace(state: BlockState, level: Level, pos: BlockPos, oldState: BlockState, movedByPiston: Boolean) {
        val entity = level.getBlockEntity(pos) as? CurtainBlockEntity ?: return
        val connected = entity.findConnectedCurtains().filter { it != pos }.minByOrNull { it.center.distanceTo(pos.center) } ?: return
        val neighbour = level.getBlockEntity(connected) as? CurtainBlockEntity ?: return
        entity.setOpenInstant(neighbour.isOpen)
    }

    override fun updateShape(state: BlockState, direction: Direction, neighborState: BlockState, level: LevelAccessor, pos: BlockPos, neighborPos: BlockPos): BlockState {
        return getUpdatedState(level, pos, state)
    }

    fun connectsTo(level: BlockGetter, pos: BlockPos, dir: Direction): Boolean {
        val entity = level.getBlockEntity(pos) as? CurtainBlockEntity
        return entity?.connectsTo(dir) ?: false
    }
    
    fun getUpdatedState(level: BlockGetter, pos: BlockPos, state: BlockState): BlockState = state
        .setValue(NORTH, connectsTo(level, pos, Direction.NORTH))
        .setValue(EAST, connectsTo(level, pos, Direction.EAST))
        .setValue(SOUTH, connectsTo(level, pos, Direction.SOUTH))
        .setValue(WEST, connectsTo(level, pos, Direction.WEST))

    companion object {
        val NORTH get() = BlockStateProperties.NORTH!!
        val EAST get() = BlockStateProperties.EAST!!
        val SOUTH get() = BlockStateProperties.SOUTH!!
        val WEST get() = BlockStateProperties.WEST!!
    }
}