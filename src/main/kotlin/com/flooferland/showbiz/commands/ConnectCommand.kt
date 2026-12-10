package com.flooferland.showbiz.commands

import com.flooferland.showbiz.commands.connect.ConnectOneCommand
import com.flooferland.showbiz.commands.connect.ConnectRegionCommand
import com.flooferland.showbiz.types.commands.base.CommandContainer
import com.flooferland.showbiz.utils.Extensions.literal

object ConnectCommand : CommandContainer("connect") {
    override fun description() = "Allows you to connect things via commands".literal
    override val children = Subcommands(
        ConnectOneCommand,
        ConnectRegionCommand,
    )
}