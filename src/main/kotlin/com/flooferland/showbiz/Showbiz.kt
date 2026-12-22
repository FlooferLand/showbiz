package com.flooferland.showbiz

import com.flooferland.showbiz.addons.data.AddonBotEntry
import com.flooferland.showbiz.addons.data.AddonData
import com.flooferland.showbiz.addons.data.AddonDataReloadListener
import com.flooferland.showbiz.items.WandItem
import com.flooferland.showbiz.network.packets.*
import com.flooferland.showbiz.registry.*
import com.flooferland.showbiz.types.*
import com.flooferland.showbiz.types.connection.ServerConnections
import com.flooferland.showbiz.types.entity.PlayerProgrammingData
import com.flooferland.showbiz.utils.DebugDraw
import com.flooferland.showbiz.utils.ShowbizEnv
import net.fabricmc.api.EnvType
import net.fabricmc.api.ModInitializer
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents
import net.fabricmc.fabric.api.event.player.UseEntityCallback
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking
import net.fabricmc.fabric.api.resource.ResourceManagerHelper
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.packs.PackType
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.decoration.ItemFrame
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import java.util.*

object Showbiz : ModInitializer {
    const val MOD_ID = "showbiz"

    @JvmField val log: Logger = LoggerFactory.getLogger(MOD_ID)

    // TODO: bots and some other things are only filled on the server but these can still be accessed from the client
    var playerPrefs = mutableMapOf<UUID, ClientCapabilitiesPacket>()
    var addonPacks = mapOf<String, Set<String>>()  // Packs to addon IDs
    var addons = mapOf<String, AddonData>()
    var config = ModConfig()
    val charts = BitChartRegistry()
    var bots = mapOf<ResourceId, AddonBotEntry>()

    override fun onInitialize() {
        // Loading config
        config = ModConfig.load()

        // Loading FFMPEG
        FFmpeg.init()

        // Making sure the JVM compiles these
        run {
            // Registries
            ModComponents.register()
            ModPackets.register()
            ModEntities.register()
            ModLivingEntities.register()
            ModSetTypes.register()
            ModBlockTags.register()
            ModBlocks.register()
            ModDecoBlocks.register()
            ModItems.register()
            ModMusicDiscs.register()
            ModItemGroups.register()
            ModSpecialRecipes.register()
            ModSounds.register()
            ModPlayerSynchedData.register()
            ModCommands.register()
            ModScreenHandlers.register()
            if (ShowbizEnv.hasComputerCraft()) {
                runCatching { ModPeripherals.register() }
            }

            // Utils
            ServerConnections.register()
            FileStorage.register()
            FileServer.register()
            UpdateChecker.register()
            ServerPackets.init()
            ServerStats.init()
            VersionMigrator.register()
            AmbientEventPlayer.register()
            DebugDraw.register()
        }

        // Services
        UpdateChecker.check()
        ServerTickEvents.START_SERVER_TICK.register { server ->
            FFmpeg.serverAvailable = FFmpeg.localAvailable
            FileServer.update(server)
        }
        ServerPlayerEvents.JOIN.register { player ->
            ServerPlayNetworking.send(player, ServerCapabilitiesPacket(hasFFmpeg = FFmpeg.localAvailable))
        }

        // Server addons
        ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(AddonDataReloadListener)

        // Bot selection
        ServerPackets.listen(BotListPacket.type) { _, ctx ->
            ServerPlayNetworking.send(ctx.player(), BotListPacket(toClient = true, bots = Showbiz.bots))
        }

        // Programming
        ServerPackets.listen(ProgrammerKeyPressPacket.type) { packet, ctx ->
            val player = ctx.player()
            val data = PlayerProgrammingData.getFromPlayer(player)
            data.heldKeys[packet.key] = packet.pressed
            data.saveToPlayer(player)
        }
        ServerPackets.listen(ProgrammerPlayerUpdatePacket.type) { packet, ctx ->
            val player = ctx.player()
            val data = PlayerProgrammingData.getFromPlayer(player)
            packet.keysToBits.forEachIndexed { i, receivedBits ->
                data.keysToBits[i].set(receivedBits)
            }
            data.saveToPlayer(player)
        }
        ServerPlayerEvents.JOIN.register { player ->
            PlayerProgrammingData.resetPlayerState(player)
            FileServer.serverPlayerUploads.remove(player.id)
        }
        ServerPlayerEvents.LEAVE.register { player ->
            PlayerProgrammingData.resetPlayerState(player)
            FileServer.serverPlayerUploads.remove(player.id)
            playerPrefs.remove(player.uuid)
        }
        ServerPlayerEvents.AFTER_RESPAWN.register { oldPlayer, newPlayer, alive ->
            val data = PlayerProgrammingData.getFromPlayer(oldPlayer)
            data.cleanBasic()
            data.saveToPlayer(newPlayer)
            FileServer.serverPlayerUploads.remove(oldPlayer.id)
        }

        // Other events
        UseEntityCallback.EVENT.register { player, level, hand, entity, result ->
            val stack = player.getItemInHand(hand)
            val item = stack.item as? WandItem ?: return@register InteractionResult.PASS
            if (entity is ItemFrame) return@register InteractionResult.PASS

            if (level !is ServerLevel) return@register InteractionResult.SUCCESS
            return@register item.useOnEntity(player, level, stack, entity, result)
        }

        // Finished
        log.info("Enjoy the show!")
        log.debug("Debugging log level enabled! More information will be printed (bogos binted 👽)")
        if (FabricLoader.getInstance().environmentType == EnvType.SERVER) {
            ShowbizServer.onInitialize()
        }
    }
}