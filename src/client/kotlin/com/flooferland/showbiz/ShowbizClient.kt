package com.flooferland.showbiz

import com.flooferland.showbiz.Showbiz.MOD_ID
import com.flooferland.showbiz.addons.AddonAssets
import com.flooferland.showbiz.addons.AddonAssetsReloadListener
import com.flooferland.showbiz.addons.AddonBot
import com.flooferland.showbiz.addons.AddonNotices
import com.flooferland.showbiz.addons.data.BotModelData
import com.flooferland.showbiz.audio.ShowbizShowAudio
import com.flooferland.showbiz.blocks.entities.StagedBotBlockEntity
import com.flooferland.showbiz.entities.BotEntity
import com.flooferland.showbiz.entities.DecorEntity
import com.flooferland.showbiz.handbook.Handbook
import com.flooferland.showbiz.handbook.HandbookReloadListener
import com.flooferland.showbiz.items.*
import com.flooferland.showbiz.items.base.GeoBlockItem
import com.flooferland.showbiz.models.GenericBlockItemModel
import com.flooferland.showbiz.registry.*
import com.flooferland.showbiz.renderers.*
import com.flooferland.showbiz.resources.ModelPartReloadListener
import com.flooferland.showbiz.screens.*
import com.flooferland.showbiz.screens.edit.CurtainControllerEditScreen
import com.flooferland.showbiz.screens.edit.ShowParserEditScreen
import com.flooferland.showbiz.types.*
import com.flooferland.showbiz.types.collidepart.CollidePartManager
import com.flooferland.showbiz.types.modelpart.ModelPartManager
import com.flooferland.showbiz.utils.Extensions.secsToTicks
import com.flooferland.showbiz.utils.MainClientBridge
import com.flooferland.showbiz.utils.ShowbizEnv
import com.flooferland.showbiz.utils.tc
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry
import net.fabricmc.fabric.api.event.player.UseBlockCallback
import net.fabricmc.fabric.api.resource.ResourceManagerHelper
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.ChatFormatting
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.MenuScreens
import net.minecraft.client.model.HumanoidModel
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.client.renderer.RenderType
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.packs.PackType
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.context.UseOnContext
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.entity.BlockEntityType
import software.bernie.geckolib.animatable.client.GeoRenderProvider
import software.bernie.geckolib.loading.`object`.BakedAnimations
import software.bernie.geckolib.renderer.GeoItemRenderer
import java.nio.file.Files
import kotlin.jvm.optionals.getOrNull

object ShowbizClient : ClientModInitializer {
    var addons: Map<String, AddonAssets> = emptyMap()
    var bots: Map<ResourceId, AddonBot> = emptyMap()

    // Ugly but these are mainly for quick lookup while rendering
    var botModels: Map<ResourceLocation, Map<String, BotModelData>> = emptyMap()
    var botAnimations: Map<ResourceLocation, Map<String, BakedAnimations>> = emptyMap()

    override fun onInitializeClient() {
        // Loading the mod
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(AddonAssetsReloadListener)
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(ModelPartReloadListener)
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(HandbookReloadListener)
        run {
            ModClientModels.register()
            ModPackets.register()
            ModClientEntities.register()
            ModClientInput.register()
            ModClientLights.register()
            ClientConnections.register()
            ClientPackets.register()
            ClientWorldRender.register()
            if (ShowbizEnv.hasIRLights()) run { IRLights.register() }
        }
        ShowbizShowAudio.init()
        StagedBotBlockEntity.soundHandler = BotSoundHandler()
        BotEntity.soundHandler = BotSoundHandler()
        for (block in ModBlocks.entries) {
            val container = FabricLoader.getInstance().getModContainer(MOD_ID).getOrNull() ?: break
            val paths = listOf(
                "assets/${MOD_ID}/geo/block/${block.id.path}.geo.json",
                "assets/${MOD_ID}/geo/${block.id.path}.geo.json",
            )
            val path = paths.firstOrNull { container.findPath(it)?.getOrNull()?.let { Files.exists(it) } == true }
            val geckoModelFound = (path != null)
            if (block.isGeckoLib != geckoModelFound && Showbiz.log.isDebugEnabled) {
                if (geckoModelFound) error("Block '${block.id}' is marked to not use GeckoLib, but a model was found? (${path})")
                else error("Block '${block.id}' is marked to use GeckoLib, but no model was found in:\n- ${paths.joinToString("\n - ")}")
            }
        }

        // Screens
        MenuScreens.register(ModScreenHandlers.ShowParserEdit.type, ::ShowParserEditScreen)
        MenuScreens.register(ModScreenHandlers.ShowBridgeEdit.type, ::ShowBridgeEditScreen)
        MenuScreens.register(ModScreenHandlers.SpotlightEdit.type, ::SpotlightEditScreen)
        MenuScreens.register(ModScreenHandlers.FloodlightEdit.type, ::FloodlightEditScreen)
        MenuScreens.register(ModScreenHandlers.CurtainControllerEdit.type, ::CurtainControllerEditScreen)
        MenuScreens.register(ModScreenHandlers.BotSelect.type, ::BotSelectScreen)
        MenuScreens.register(ModScreenHandlers.BitView.type, ::BitViewScreen)

        // Entity renderers (should find a nicer way to register these)
        @Suppress("UNCHECKED_CAST")
        run {
            fun <T> add(modBlock: ModBlocks, renderer: BlockEntityRendererProvider<T>) where T: BlockEntity =
                BlockEntityRenderers.register(
                    modBlock.entityType as BlockEntityType<T>,
                    renderer
                )
            JukeboxLyricRenderer.register()
            add(ModBlocks.StagedBot, ::StagedBotBlockEntityRenderer)
            add(ModBlocks.ReelToReel, ::ReelToReelBlockEntityRenderer)
            add(ModBlocks.ShowSelector, ::ShowSelectorBlockEntityRenderer)
            add(ModBlocks.CurtainBlock, ::CurtainBlockEntityRenderer)
            add(ModBlocks.Spotlight, ::SpotlightBlockEntityRenderer)
            add(ModBlocks.Cymbal, ::CymbalBlockEntityRenderer)
            add(ModBlocks.ReelHolder, ::ReelHolderBlockEntityRenderer)
            add(ModBlocks.Programmer, ::ProgrammerBlockEntityRenderer)
            add(ModBlocks.Monitor, ::MonitorBlockEntityRenderer)

            EntityRendererRegistry.register(ModClientEntities.ModelPart.type, ::ModelPartEntityRenderer)
            EntityRendererRegistry.register(ModClientEntities.CollidePart.type, ::CollidePartEntityRenderer)
            EntityRendererRegistry.register(ModClientEntities.Decor.type, ::DecorEntityRenderer)

            EntityRendererRegistry.register(ModEntities.Plush.type, ::PlushEntityRenderer)

            EntityRendererRegistry.register(ModLivingEntities.Bot.type, ::BotEntityRenderer)
            EntityRendererRegistry.register(ModLivingEntities.Prop.type, ::PropEntityRenderer)
            EntityRendererRegistry.register(ModLivingEntities.Floodlight.type, ::FloodlightEntityRenderer)
            EntityRendererRegistry.register(ModLivingEntities.Seat.type, ::SeatEntityRenderer)

            /*mapOf(
                ModDecoEntities.Moonshine to ::MoonshinePropEntityRenderer
            ).forEach { (key, value) -> EntityRendererRegistry.register(key.type, value) }*/
        }

        // GeckoLib renderers
        // TODO: Automate GeckoLib item renderers, the same way I did for the block ones
        (ModItems.Wand.item as WandItem).renderProviderHolder.value = object : GeoRenderProvider {
            var renderer: WandItemRenderer? = null
            override fun getGeoItemRenderer(): WandItemRenderer {
                if (renderer == null) renderer = WandItemRenderer()
                return renderer!!
            }
        }
        (ModItems.Plush.item as PlushItem).renderProviderHolder.value = object : GeoRenderProvider {
            var renderer: PlushItemRenderer? = null
            override fun getGeoItemRenderer(): PlushItemRenderer {
                if (renderer == null) renderer = PlushItemRenderer()
                return renderer!!
            }
        }
        (ModItems.Prop.item as PropItem).renderProviderHolder.value = object : GeoRenderProvider {
            var renderer: PropItemRenderer? = null
            override fun getGeoItemRenderer(): PropItemRenderer {
                if (renderer == null) renderer = PropItemRenderer()
                return renderer!!
            }
        }
        (ModItems.Colander.item as ColanderItem).renderProviderHolder.value = object : GeoRenderProvider {
            var renderer: ColanderArmorRenderer? = null
            override fun <T : LivingEntity?> getGeoArmorRenderer(livingEntity: T?, itemStack: ItemStack?, equipmentSlot: EquipmentSlot?, original: HumanoidModel<T?>?): HumanoidModel<*>? {
                if (renderer == null) renderer = ColanderArmorRenderer()
                return renderer!!
            }
        }
        for (block in ModBlocks.entries) {
            if (!block.isGeckoLib) continue
            val item = block.item as? GeoBlockItem ?: continue
            item.renderProviderHolder.value = object : GeoRenderProvider {
                var renderer = object : GeoItemRenderer<GeoBlockItem>(GenericBlockItemModel(block.id)) {}
                override fun getGeoItemRenderer() = renderer
            }
        }

        // Block properties / render layers
        for (block in ModBlocks.entries) {
            if (block.model?.transparent != true) continue
            BlockRenderLayerMap.INSTANCE.putBlock(block.block, RenderType.cutout())
        }
        for (deco in ModDecoBlocks.children) {
            if (deco.transparent) BlockRenderLayerMap.INSTANCE.putBlock(deco.block, RenderType.cutout())
        }

        // World
        ClientTickEvents.END_WORLD_TICK.register { level ->
            // Global errors that can't display on bots
            if (StagedBotBlockEntityRenderer.renderExceptionCountdown <= 0 && BotErrors.isNotEmpty()) {
                for (err in BotErrors.getAll()) {
                    if (err.bot != null) continue
                    val message = "Render error '${err.name}'${err.botId?.let { " for bot '$it'" } ?: ""}: ${err.context}"
                    Showbiz.log.error(message)
                    Minecraft.getInstance()?.player?.displayClientMessage(
                        Component.literal(message + "\n").withStyle(ChatFormatting.RED).append("Please check the game logs."),
                        false
                    )
                }
                StagedBotBlockEntityRenderer.renderExceptionCountdown = 5f.secsToTicks().toFloat()
            } else {
                StagedBotBlockEntityRenderer.renderExceptionCountdown -= 1
            }
            BotErrors.clear()
        }
        ClientPlayConnectionEvents.JOIN.register { listener, sender, minecraft ->
            resetAssetErrors()
            val player = minecraft.player ?: return@register

            // Temporary beta warning
            val logo = Component.literal("Showbiz").withStyle(ChatFormatting.RED, ChatFormatting.BOLD)
            val version = Component.literal(UpdateChecker.currentVersion).withStyle(ChatFormatting.GRAY, ChatFormatting.UNDERLINE, ChatFormatting.BOLD)
            val text =
                logo.append(" ").append(version).append("\n")
                    .append(
                        Component.literal("WARNING: \n").withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD)
                            .append(Component.literal(
                                "Showbiz is still in very early access.\n" +
                                        "Expect the mod's blocks, items, and other things to vanish or break when you update the mod.\n"
                            ).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD)),
                    )
            if (AddonNotices.shouldShowScreen()) {
                text.append(AddonNotices.getText())
            }
            player.displayClientMessage(text, false)

            // Version check
            if (UpdateChecker.shouldNotify())
                minecraft.player?.displayClientMessage(UpdateChecker.getMessage(), false)

            // Capabilities
            ClientPackets.sendCapabilities()
        }

        // Handbook ponder
        ItemTooltipCallback.EVENT.register { stack, context, flag, components ->
            val key = ModClientInput.OpenInHandbook.mapping.translatedKeyMessage
            val itemId = BuiltInRegistries.ITEM.getKey(stack.item)
            if (!Handbook.cache.items.has(itemId)) return@register
            val comp = tc("other", "open_in_handbook", key)
                .withStyle(ChatFormatting.BOLD, ChatFormatting.GRAY)
            components.add(1, comp)
        }

        // Hacks
        UseBlockCallback.EVENT.register { player, level, hand, hitResult ->
            val stack = player.getItemInHand(hand) ?: return@register InteractionResult.PASS
            val item = stack.item ?: return@register InteractionResult.PASS
            when (item) {
                is PropItem -> { return@register item.useOn(UseOnContext(player, hand, hitResult)) }
                is PlushItem -> { return@register item.useOn(UseOnContext(player, hand, hitResult)) }
            }
            InteractionResult.PASS
        }

        // DARN YOU SPLIT SOURCESETS
        MainClientBridge.reportServerConnectionSize = { DebugOverlay.reportServerConnectionSize(it) }
        MainClientBridge.getLocalPlayer = { Minecraft.getInstance()?.player as? Player }
        MainClientBridge.getEntityByUuid = { level, uuid -> (level as? ClientLevel)?.entitiesForRendering()?.firstOrNull { it.uuid == uuid } }
        MainClientBridge.reloadPacks = { packIds ->
            val minecraft = Minecraft.getInstance()
            minecraft.execute { AddonAssetsReloadListener.reloadPacks(packIds) }
        }
        AddonNotices.clientShowScreen = {
            val minecraft = Minecraft.getInstance()
            minecraft.execute { minecraft.setScreen(AddonNoticeScreen(minecraft.screen)) }
        }
        ReelItem.openScreenClient = { stack ->
            val minecraft = Minecraft.getInstance()
            minecraft.execute { Minecraft.getInstance()?.setScreen(ReelManagerScreen(stack)) }
        }
        ModelPartManager.clientInstancer = { owner, block, customParts -> ClientModelPartInstance(owner, block.id, customParts) }
        CollidePartManager.clientInstancer = { owner -> ClientCollidePartInstance(owner) }
        StagedBotBlockEntity.decor = DecorEntity.decorTick
        BotEntity.decor = DecorEntity.decorTick
    }

    fun getDeltaTime(): Float {
        val timer = Minecraft.getInstance()?.timer ?: return 0f
        return timer.gameTimeDeltaTicks.coerceAtMost(1.25f) + timer.getGameTimeDeltaPartialTick(true)
    }

    fun resetAssetErrors() {
        BotErrors.clear()
        StagedBotBlockEntityRenderer.renderExceptionCountdown = 0f
    }
}