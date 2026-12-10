package com.flooferland.showbiz.types.commands.base

import com.flooferland.showbiz.types.commands.Command
import com.flooferland.showbiz.types.commands.CommandContext
import net.minecraft.network.chat.Component

abstract class CommandContainer(name: String) : Command(name) {
    override val showHelpOnRun = true
    override fun description() = Component.literal("You probably meant to use a sub-command")!!
    override fun run(ctx: CommandContext) = Response.empty()

    override abstract val children: Subcommands
}