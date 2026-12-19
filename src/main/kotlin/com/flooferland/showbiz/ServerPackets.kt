package com.flooferland.showbiz

import com.flooferland.showbiz.Showbiz.MOD_ID
import com.flooferland.showbiz.network.packets.BotListSelectPacket
import com.flooferland.showbiz.network.packets.ClientCapabilitiesPacket
import com.flooferland.showbiz.network.packets.ModelPartInteractPacket
import com.flooferland.showbiz.registry.ModSounds
import com.flooferland.showbiz.types.IBot
import com.flooferland.showbiz.types.SemVer
import com.flooferland.showbiz.types.modelpart.ModelPartManager
import com.flooferland.showbiz.utils.Extensions.gray
import com.flooferland.showbiz.utils.Extensions.literal
import com.flooferland.showbiz.utils.Extensions.markDirtyNotifyAll
import com.flooferland.showbiz.utils.Extensions.notifyPermissionError
import com.flooferland.showbiz.utils.Extensions.plus
import com.flooferland.showbiz.utils.Extensions.red
import com.flooferland.showbiz.utils.Extensions.reset
import com.flooferland.showbiz.utils.Extensions.secsToTicks
import com.flooferland.showbiz.utils.Extensions.yellow
import dev.ryanhcode.sable.companion.SableCompanion
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking
import net.minecraft.network.chat.Component
import net.minecraft.network.protocol.common.ClientboundDisconnectPacket
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import net.minecraft.sounds.SoundSource
import net.minecraft.world.level.block.entity.BlockEntity
import kotlin.time.Instant

/** Prevents Fabric's broken as hell packet system from silently not registering receivers on the same packet */
object ServerPackets {
    private val handlers = hashMapOf<CustomPacketPayload.Type<*>, MutableList<ServerPlayNetworking.PlayPayloadHandler<*>>>()
    private val registered = hashSetOf<CustomPacketPayload.Type<*>>()

    /** Can register and run several handler for the same packet. Ensures the block runs on the server thread */
    @Suppress("UNCHECKED_CAST")
    fun <T : CustomPacketPayload> listen(type: CustomPacketPayload.Type<T>, handler: ServerPlayNetworking.PlayPayloadHandler<T>) {
        ServerPackets.handlers.getOrPut(type) { mutableListOf() }.add(handler)
        if (!registered.add(type)) return
        ServerPlayNetworking.registerGlobalReceiver(type) { packet, context ->
            context.server().execute {
                ServerPackets.handlers[packet.type()]?.forEach {
                    (it as ServerPlayNetworking.PlayPayloadHandler<CustomPacketPayload>).receive(packet, context)
                }
            }
        }
    }

    fun init() {
        // Model parts
        ServerPackets.listen(ModelPartInteractPacket.type) { packet, context ->
            val player = context.player()
            if (player.uuid != packet.player) return@listen
            val level = player.serverLevel() ?: return@listen

            // TODO: Do a more secure distance check for model part interaction (raycast)
            val ownerPos = packet.ownerId.grabPos(level) ?: return@listen
            val ownerBlockPos = packet.ownerId.grabBlockPos(level) ?: return@listen
            val distance = SableCompanion.INSTANCE.distanceSquaredWithSubLevels(level, player.position(), ownerPos)
            val maxReach = ModelPartManager.getMaxReach(player).let { it * it }
            if (distance > maxReach) {
                Showbiz.log.info("Player ${player.name.string} shouldn't have been able to reach a modelpart block. Reach hacks?")
                return@listen
            }

            if (!player.mayInteract(level, ownerBlockPos)) {
                player.notifyPermissionError()
                return@listen
            }

            val interactable = packet.ownerId.grabModelPart(level) ?: return@listen
            val key = interactable.getInteractionMapping()[packet.name] ?: return@listen
            interactable.onInteract(key, level, player)
        }

        ServerPackets.listen(BotListSelectPacket.type) { packet, ctx ->
            val bot = packet.bot.grabConnectable(ctx.player().level()) as? IBot ?: return@listen
            fun hash() = bot.botId.hashCode() + bot.botVariant.hashCode()

            val before = hash()
            bot.botId = packet.botId
            bot.botVariant = packet.botVariant
            if (bot is BlockEntity) bot.markDirtyNotifyAll()

            if (before != hash()) {
                ctx.player().playNotifySound(ModSounds.Select.event, SoundSource.PLAYERS, 0.1f, 1.4f)
            }
        }

        // Checking client capabilities and kicking players
        ServerPackets.listen(ClientCapabilitiesPacket.type) { packet, ctx ->
            val player = ctx.player() ?: return@listen
            val server = ctx.server() ?: return@listen
            fun kickPlayer(reason: Component) {
                val reason = reason + "\n\nYou may join if you try again, but your game may crash or something else will break".literal
                player.connection.send(ClientboundDisconnectPacket(reason))
                ShowbizServer.allowedBadPlayers[player.uuid] = 40.secsToTicks()
            }
            if (player.uuid in ShowbizServer.allowedBadPlayers) {
                player.sendSystemMessage("You joined the game in an unstable state.\nThe Showbiz mod or an addon is out of date.\nPlease do not report any bugs".literal.red)
                return@listen
            }

            // Build
            runCatching {
                if (packet.buildStamp == 0L || UpdateChecker.buildStamp == 0L) {
                    Showbiz.log.warn("Build timestamps are empty (client=${packet.buildStamp}, server=${UpdateChecker.buildStamp})")
                    return@runCatching
                }

                val padSecs = 50
                val clientStamp = Instant.fromEpochSeconds(packet.buildStamp)
                val serverStamp = Instant.fromEpochSeconds(UpdateChecker.buildStamp)

                if (serverStamp.epochSeconds > clientStamp.epochSeconds + padSecs) {
                    val reason = "The Showbiz mod is out of date.\n\n".literal + "Your version was built on $clientStamp\n" + "Server version was built on $serverStamp"
                    kickPlayer(reason)
                    return@listen
                } else if (serverStamp.epochSeconds + padSecs < clientStamp.epochSeconds) {
                    val text = "Your Showbiz mod is newer than the one installed on the server".literal.yellow
                    player.displayClientMessage(text, false)
                }
            }

            // Addons
            val playerAddons = packet.addons
            for ((addonId, addon) in Showbiz.addons) {
                /** Returns true if kicked */
                fun badAddon(reason: Component): Boolean {
                    if (addonId == MOD_ID || addonId.startsWith(MOD_ID) || server.isSingleplayer) {
                        player.sendSystemMessage(reason)
                        return false
                    }
                    kickPlayer(reason)
                    return true
                }

                // Checking presence
                if (!playerAddons.containsKey(addonId)) {
                    val reason = ("Missing Showbiz addon ".literal + "$addonId v${addon.manifest.addon.version}".literal.yellow)
                        .append("\n\n".literal.reset)
                        .append("Installed addons:\n" + "[${playerAddons.keys.sorted().joinToString(", ")}]\n\n")
                        .append("Server addons:\n" + "[${Showbiz.addons.keys.sorted().joinToString(", ")}]\n\n")
                    if (badAddon(reason)) return@listen
                }

                // Getting the versions (skips if null cuz the manifest might be missing on the client)
                val serverVersion = SemVer(addon.manifest.addon.version)
                val playerVersion = playerAddons[addonId] ?: run {
                    Showbiz.log.warn("Couldn't find a version for the addon '$addonId'")
                    continue
                }

                // Comparing
                if (playerVersion.lesserThan(serverVersion) ?: false) {
                    val reason = Component.literal("Showbiz addon out of date: ")
                        .append(addonId.literal.gray)
                        .append(" (v${playerVersion})\n")
                        .append("v$serverVersion is installed on the server")
                    if (badAddon(reason)) return@listen
                }
                if (playerVersion.string != serverVersion.string) {
                    player.sendSystemMessage(Component.literal("Showbiz addon '${addonId}' version mismatch ($playerVersion != $serverVersion)"))
                }
            }

            // Saving the capabilities
            Showbiz.playerPrefs[player.uuid] = packet
            Showbiz.log.debug("Player '${player.name.string}' preferences: ${packet.toString()}")
        }
    }
}