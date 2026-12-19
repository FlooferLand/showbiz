package com.flooferland.showbiz.utils

import net.minecraft.util.FastColor
import java.awt.Color
import java.util.*

/** Because Minecraft's colour classes suck */
object ColorUtils {
    fun fromHexRgb(string: String): Result<Int> =
        runCatching { Color.decode(string).rgb }

    fun toHexRgb(rgb: Int): String =
        String.format(Locale.ROOT, "#%06x", Integer.valueOf(rgb and 0x00FFFFFF))

    fun toStringRgb(packedColor: Int) =
        "${FastColor.ARGB32.red(packedColor)}, ${FastColor.ARGB32.green(packedColor)}, ${FastColor.ARGB32.blue(packedColor)}"
}