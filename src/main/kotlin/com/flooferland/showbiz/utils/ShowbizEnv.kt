package com.flooferland.showbiz.utils

import com.flooferland.showbiz.Showbiz
import net.fabricmc.api.EnvType
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.Util
import java.net.URI
import java.nio.file.Path

/** Environment/system utilities */
object ShowbizEnv {
    private val devEnv: Boolean by lazy { FabricLoader.getInstance()?.isDevelopmentEnvironment == true }

    //region System stuff
    fun openFileManager(path: Path) {
        val dir = path.toFile().also { runCatching { it.mkdirs() } }
        val os = System.getProperty("os.name")?.lowercase() ?: ""
        when {
            os.contains("win") -> {
                ProcessBuilder("explorer.exe", dir.absolutePath).start()
            }
            os.contains("mac") || os.contains("osx") -> {
                ProcessBuilder("open", dir.absolutePath).start()
            }
            else -> {
                ProcessBuilder("xdg-open", dir.absolutePath).start()
            }
        }
    }

    fun openLink(url: String) {
        try {
            val uri = URI(url)
            Util.getPlatform().openUri(uri)
        } catch (e: Exception) {
            Showbiz.log.error("Failed to open URL '${url}'", e)
        }
    }
    //endregion

    //region Mod stuff
    fun hasComputerCraft() =
        FabricLoader.getInstance()?.getModContainer("computercraft")?.isPresent == true
    fun hasIRLights() =
        FabricLoader.getInstance()?.getModContainer("irl-redactor")?.isPresent == true
    fun hasIris() =
        FabricLoader.getInstance()?.getModContainer("iris")?.isPresent == true
    fun hasVeil() =
        FabricLoader.getInstance()?.getModContainer("veil")?.isPresent == true
    //endregion

    //region Game stuff
    fun isDedicatedServer() =
        FabricLoader.getInstance()?.environmentType == EnvType.SERVER
    //endregion

    //region Dev stuff
    fun isDev() = devEnv
    fun devThrow(text: String, error: Exception? = null) {
        if (isDev()) error("DEVTHROW: $text\n$error") else Showbiz.log.error(text, error)
    }
    fun <T> assert(a: T, b: T, ctx: String) where T: Comparable<T> {
        if (a != b) devThrow("Assertion failed: $a != $b ($ctx)")
    }
    //endregion
}