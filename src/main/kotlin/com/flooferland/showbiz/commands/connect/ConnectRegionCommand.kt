package com.flooferland.showbiz.commands.connect

import com.flooferland.showbiz.types.commands.Command
import com.flooferland.showbiz.types.commands.CommandContext
import com.flooferland.showbiz.types.connection.IConnectable
import com.flooferland.showbiz.utils.Extensions.literal
import com.flooferland.showbiz.utils.Extensions.markDirtyNotifyAll
import net.minecraft.core.BlockPos
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.phys.AABB

object ConnectRegionCommand : Command("region") {
    override fun description() = "Connects a bunch of listeners to a single source".literal

    val source = args.block("source")
    val port = args.word("port").suggests { ctx, builder ->
        val source = ctx.getArgument(source)
        val connectable = ctx.serverLevel.getBlockEntity(source) as? IConnectable
        connectable?.connectionManager?.outputs?.keys?.forEach { builder.suggest(it) }
        builder.buildFuture()
    }
    val listenerStart = args.block("pos1")
    val listenerEnd = args.block("pos2")

    override fun run(ctx: CommandContext): Response {
        val source = ctx.getConnectable(source) ?: return Response.failure("Source isn't connectable")
        val port = ctx.getArgument(port)
        val start = ctx.getArgument(listenerStart)
        val end = ctx.getArgument(listenerEnd)

        val output = source.connectionManager.outputs.entries.firstOrNull { it.key == port }?.value ?: return Response.failure("Port not found")

        val level = ctx.serverLevel
        val area = AABB(start.center, end.center)
        var bound = 0

        // Blocks
        for (pos in BlockPos.betweenClosedStream(area)) {
            val connectable = level.getBlockEntity(pos) as? IConnectable ?: continue
            if (!connectable.connectionManager.inputs.containsKey(output.id)) continue
            if (output.bindListener(connectable)) {
                bound += 1
            }
        }

        // Entities
        for (entity in level.getEntitiesOfClass(LivingEntity::class.java, area)) {
            if (entity !is IConnectable) continue
            if (!entity.connectionManager.inputs.containsKey(output.id)) continue
            if (output.bindListener(entity)) {
                bound += 1
            }
        }

        if (source is BlockEntity) {
            source.markDirtyNotifyAll()
        }
        return Response.success("Connected $bound listeners!")
    }
}