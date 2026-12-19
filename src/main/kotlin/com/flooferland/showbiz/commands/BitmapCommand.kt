package com.flooferland.showbiz.commands

import com.flooferland.bizlib.bits.BitChartStore
import com.flooferland.showbiz.Showbiz
import com.flooferland.showbiz.show.Drawer
import com.flooferland.showbiz.types.commands.Command
import com.flooferland.showbiz.types.commands.CommandContext
import com.flooferland.showbiz.utils.Extensions.aqua
import com.flooferland.showbiz.utils.Extensions.darkGray
import com.flooferland.showbiz.utils.Extensions.gray
import com.flooferland.showbiz.utils.Extensions.green
import com.flooferland.showbiz.utils.Extensions.hover
import com.flooferland.showbiz.utils.Extensions.literal
import com.flooferland.showbiz.utils.Extensions.plus
import com.flooferland.showbiz.utils.Extensions.plusAssign
import com.flooferland.showbiz.utils.Extensions.reset
import net.minecraft.commands.SharedSuggestionProvider
import net.minecraft.network.chat.Component

object BitmapCommand : Command("bitmap") {
    override fun description() = Component.literal("Please type in a bitmap name (ex: rae, faz)")!!

    val map = args.word("map")
        .suggests { _, builder ->
            SharedSuggestionProvider.suggest(Showbiz.charts.ids, builder)
        }
    val fixture = args.word("fixture")
        .suggests { ctx, builder ->
            val strings = run {
                val map = ctx.getArgument(map)
                BitChartStore.get(map)?.fixtures?.keys?.toTypedArray() ?: emptyArray<String>()
            }
            SharedSuggestionProvider.suggest(strings, builder)
        }
        .optional()

    override fun run(ctx: CommandContext): Response {
        val map = ctx.getArgument(map)
        val chart = BitChartStore.get(map) ?: return Response.failure("Failed to find chart '$map'")
        val mapping = chart.fixtures ?: return Response.failure("Failed to find fixtures for chart '$map'")

        val fixture = ctx.getArgument(fixture) ?: run {
            val built = "Fixtures for the '$map' mapping:\n".literal
            for ((fixture, _) in mapping) {
                built += fixture.literal + "\n"
            }
            built += "Add '$map' to the end of the command to view the bitmap for a fixture"
            return Response.success(built)
        }

        val movements = mapping[fixture] ?: return Response.failure("Failed to get fixture '$fixture' in map '$map'")
        val built = "Bits for '$map/$fixture':\n".literal
        for ((moveName, moveBit) in movements.namedBits) {
            val moveComp = "- ".literal.reset + moveName.literal.green + ": ".literal.reset + "$moveBit".literal.aqua + "\n".literal.darkGray
            built += moveComp.hover(Drawer.formatBitAsComp(moveBit) + " (${Drawer.fromBit(moveBit).toStringEnglish()} drawer)".literal.gray)
        }
        return Response.success(built)
    }
}
