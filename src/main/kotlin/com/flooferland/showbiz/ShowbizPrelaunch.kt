package com.flooferland.showbiz

import net.fabricmc.api.EnvType
import net.fabricmc.loader.api.FabricLoader
import net.fabricmc.loader.api.ModContainer
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint
import net.fabricmc.loader.api.metadata.ModMetadata
import net.fabricmc.loader.api.metadata.version.VersionPredicate
import net.fabricmc.loader.impl.FormattedException
import kotlin.jvm.optionals.getOrNull

class ShowbizPrelaunch : PreLaunchEntrypoint {
    private data class Dependency(val id: String, val metadata: ModMetadata, val versions: Collection<VersionPredicate>)

    override fun onPreLaunch() {
        when (FabricLoader.getInstance().environmentType) {
            EnvType.CLIENT -> onClientPreLaunch()
            EnvType.SERVER -> {}
        }
    }

    //region Client
    fun onClientPreLaunch() {
        checkDependency("irl-redactor", "IRLights", optional = true, otherwise = "The IRLights lighting backend won't work without it")
        if (findMod("iris") != null && findMod("veil") != null) {
            Showbiz.log.error("You might run into issues running Veil and Iris together, as they are both installed")
        }
    }

    private fun findMod(depId: String): ModContainer? {
        return FabricLoader.getInstance().getModContainer(depId).getOrNull()
    }

    private fun getDependencyVersions(depId: String): Collection<VersionPredicate> {
        val showbiz = findMod(Showbiz.MOD_ID) ?: error("Failed to get mod container")
        val versions = showbiz.metadata.dependencies.firstOrNull { it.modId == depId }?.versionRequirements ?: error("Failed to find versions for dependency '${depId}' in mod metadata")
        return versions
    }

    private fun findDependency(depId: String): Dependency? {
        val versions = getDependencyVersions(depId)
        val container = findMod(depId) ?: return null
        return Dependency(depId, container.metadata, versions)
    }

    private fun ensureDependency(depId: String, depName: String) {
        checkDependency(depId, depName, optional = false)
    }
    private fun checkDependency(depId: String, depName: String, optional: Boolean = false, otherwise: String? = null) {
        val depVersion = getDependencyVersions(depId)
        val dep = findDependency(depId)
        if (dep != null) {
            val version = dep.metadata.version
            val matches = depVersion.any { it.test(version) }
            if (!matches) {
                throw FormattedException(
                    "Wrong $depName version",
                    "The Showbiz mod requires $depName in the version range $depVersion (found $version)"
                )
            }
        } else {
            val mod = "$depId in the version range $depVersion"
            if (optional) {
                Showbiz.log.warn("You might need $depName $mod. ${otherwise.orEmpty()}")
            } else {
                throw FormattedException(
                    "Missing dependency",
                    "The Showbiz mod requires the $depName $mod"
                )
            }
        }
    }
    //endregion
}