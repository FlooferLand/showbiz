package com.flooferland.showbiz.types.commands

import com.flooferland.showbiz.types.connection.IConnectable
import com.mojang.brigadier.context.CommandContext
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.arguments.coordinates.Coordinates
import net.minecraft.core.BlockPos
import net.minecraft.server.level.ServerLevel

class CommandContext(val inner: CommandContext<CommandSourceStack>, val source: CommandSource = CommandSource(inner.source)) {
    val serverLevel = inner.source.level as ServerLevel

    fun getConnectable(coords: CommandArgument<Coordinates>): IConnectable? =
        getArgument(coords).let { serverLevel.getBlockEntity(it) as? IConnectable }
    fun getConnectable(coords: CommandArgument.Optional<Coordinates>): IConnectable? =
        getArgument(coords)?.let { serverLevel.getBlockEntity(it) as? IConnectable }

    fun getArgument(arg: CommandArgument<Coordinates>): BlockPos =
        getArgument<Coordinates>(arg).getBlockPos(inner.source)
    fun getArgument(arg: CommandArgument.Optional<Coordinates>): BlockPos? =
        getArgument<Coordinates>(arg)?.getBlockPos(inner.source)

    fun <T> getArgument(arg: CommandArgument<T>): T =
        inner.getArgument(arg.name, arg.clazz)
    fun <T> getArgument(arg: CommandArgument.Optional<T>): T? =
        if (hasArgument(arg.arg)) getArgument(arg.arg) else null

    fun <T> hasArgument(arg: CommandArgument<T>): Boolean =
        try { inner.getArgument(arg.name, arg.clazz); true } catch (e: Exception) { false }
}