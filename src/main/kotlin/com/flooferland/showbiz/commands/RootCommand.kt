package com.flooferland.showbiz.commands

import com.flooferland.showbiz.Showbiz
import com.flooferland.showbiz.types.commands.Command
import com.flooferland.showbiz.types.commands.CommandContext
import com.flooferland.showbiz.utils.Extensions.gray
import com.flooferland.showbiz.utils.Extensions.literal
import com.flooferland.showbiz.utils.Extensions.plus
import net.minecraft.network.chat.Component

object RootCommand : Command(Showbiz.MOD_ID) {
    override val showHelpOnRun = true
    override fun description() = Component.translatable("text.mod.description") +
            "\n(You probably intended to use the subcommands)".literal.gray
    override val children = Subcommands(
        ConfigCommand,
        ConnectCommand,
        BitmapCommand,
        WikiCommand,
        StatCommand,
        ReloadCommand,
    )
    override fun run(ctx: CommandContext) = Response.empty()
}
