package com.flooferland.showbiz.types

import com.flooferland.bizlib.bits.BitChartStore
import com.flooferland.showbiz.Showbiz
import net.minecraft.util.FastColor

class BitChartRegistry {
    val ids = mutableSetOf<String>()
    val extensions = mutableSetOf<String>()
    val idsToInfo = mutableMapOf<String, Info>()
    val extensionToInfo = mutableMapOf<String, Info>()
    val extensionToId = mutableMapOf<String, String>()
    val size get() = ids.size

    init {
        add(id = RAE_ID, Info(extension = "rshw", color = 0xAF4F2B))
        add(id = WP5_ID, Info(extension = "wp5shw", color = 0x9b8058))
        add(id = FAZ_ID, Info(extension = "fshw", color = 0x533021))
        add(id = FAZTOYS_ID, Info(extension = "tshw", color = 0x204A8D))
        add(id = CEC_ID, Info(extension = "cshw", color = 0x7b6d47))
    }

    fun add(id: String, info: Info) {
        ids += id
        extensions.addAll(info.extensions)
        idsToInfo[id] = info
        for (ext in info.extensions) {
            extensionToInfo[ext] = info
            extensionToId[ext] = id
        }

        try { BitChartStore.init(id) }
        catch (e: Throwable) {
            Showbiz.log.error("Failed to load chart '$id': $e")
        }
    }

    fun getColorId(id: String? = null): Int =
        id?.let { idsToInfo[it]?.color } ?: 0xFFFFFFFF.toInt()

    fun getColorExt(ext: String? = null): Int =
        ext?.let { extensionToInfo[it]?.color } ?: 0xFFFFFFFF.toInt()

    fun checkExtension(ext: String): Boolean {
        if (Showbiz.charts.extensionToId[ext] != null) return true
        return ext.endsWith("shw") && ext != "shw"
    }

    data class Info(val extensions: List<String>, val color: Int) {
        constructor(extension: String, color: Int) : this(listOf(extension), FastColor.ARGB32.opaque(color))
    }

    companion object {
        val verityExt = listOf("verityshw", "vshw")

        const val RAE_ID = "rae"
        const val WP5_ID = "wp5"
        const val FAZ_ID = "faz"
        const val CEC_ID = "cec"
        const val FAZTOYS_ID = "toy"
        const val FAZMANGLE_ID = "mgl"

        // TODO: Figure out a replacement for having to include a default show mapping in most systems.
        //       Most of the things using this shouldn't have any mapping assigned
        const val DEFAULT = RAE_ID
    }
}