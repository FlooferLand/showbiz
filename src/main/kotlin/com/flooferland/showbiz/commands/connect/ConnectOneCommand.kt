package com.flooferland.showbiz.commands.connect

import com.flooferland.showbiz.types.commands.Command
import com.flooferland.showbiz.types.commands.CommandContext
import com.flooferland.showbiz.types.connection.IConnectable
import com.flooferland.showbiz.utils.Extensions.literal
import com.flooferland.showbiz.utils.Extensions.markDirtyNotifyAll
import net.minecraft.world.level.block.entity.BlockEntity

object ConnectOneCommand : Command("one") {
    override fun description() = "Allows you to connect things via commands".literal

    val source = args.block("source")
    val port = args.word("port").suggests { ctx, builder ->
        val source = ctx.getArgument(source)
        val connectable = ctx.serverLevel.getBlockEntity(source) as? IConnectable
        connectable?.connectionManager?.outputs?.keys?.forEach { builder.suggest(it) }
        builder.buildFuture()
    }
    val listener = args.block("listener")

    override fun run(ctx: CommandContext): Response {
        val source = ctx.getConnectable(source) ?: return Response.failure("Source isn't connectable")
        val listener = ctx.getConnectable(listener) ?: return Response.failure("Listener isn't connectable")
        val port = ctx.getArgument(port)

        // TODO: Add support for entities
        val output = source.connectionManager.outputs.entries.firstOrNull { it.key == port }?.value ?: return Response.failure("Port not found")
        output.bindListener(listener)
        if (source is BlockEntity) {
            source.markDirtyNotifyAll()
        }

        return Response.success("Connected!")
    }
}