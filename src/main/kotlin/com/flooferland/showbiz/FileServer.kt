package com.flooferland.showbiz

import com.flooferland.bizlib.RawShowData
import com.flooferland.bizlib.formats.RshowFormat
import com.flooferland.showbiz.FileStorage.fetchShowInfos
import com.flooferland.showbiz.items.ReelItem
import com.flooferland.showbiz.network.packets.*
import com.flooferland.showbiz.network.packets.FileUploadResponsePacket.ServerMessage
import com.flooferland.showbiz.registry.ModComponents
import com.flooferland.showbiz.types.FFmpeg
import com.flooferland.showbiz.types.FFmpeg.AudioSettings
import com.flooferland.showbiz.types.FFmpeg.Settings
import com.flooferland.showbiz.types.ServerPlayerFileUpload
import com.flooferland.showbiz.types.WavHeader
import com.flooferland.showbiz.utils.Extensions.getHeldItem
import com.flooferland.showbiz.utils.Extensions.literal
import com.flooferland.showbiz.utils.Extensions.red
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking
import net.minecraft.ChatFormatting
import net.minecraft.network.chat.Component
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import java.nio.file.*
import kotlin.io.path.extension

object FileServer {
    var serverPlayerUploads = mutableMapOf<Int, ServerPlayerFileUpload>()
    var showWatchService: WatchService? = null

    var error: Throwable? = null

    private fun makeWatchService(): WatchService = FileSystems.getDefault().newWatchService().also {
        runCatching { Files.createDirectories(FileStorage.SHOWS_DIR) }
        try {
            FileStorage.SHOWS_DIR.register(
                it,
                StandardWatchEventKinds.ENTRY_CREATE,
                StandardWatchEventKinds.ENTRY_DELETE,
                StandardWatchEventKinds.ENTRY_MODIFY
            )
            error = null
        } catch (err: Throwable) {
            Showbiz.log.error("Failed to open watch service on ${FileStorage.SHOWS_DIR}: $err")
            error = err
        }
    }

    fun register() {
        showWatchService = makeWatchService()
        ServerWorldEvents.LOAD.register { server, level ->
            if (showWatchService == null || error != null) {
                showWatchService = makeWatchService()
            }
        }
        ServerPlayerEvents.JOIN.register { player ->
            if (error != null) {
                player.sendSystemMessage(error.toString().literal.red)
            }
        }

        // Show files
        ServerPackets.listen(ShowFileListPacket.type) { _, ctx -> sendShowsToClient(ctx.player()) }
        ServerPackets.listen(ShowFileSelectPacket.type) { packet, ctx ->
            val player = ctx.player()
            val reel = player.getHeldItem { it.item is ReelItem }
            if (reel == null) return@listen
            val selected = packet.selected
            val shows = runCatching { FileStorage.fetchShowPaths() }.onFailure { Showbiz.log.error(it.toString()) }.getOrNull()
            if (shows.isNullOrEmpty()) {
                serverError("No shows found on the server", player)
                return@listen
            }
            if (shows.none { it.key == selected.id }) {
                serverError("Show file '$selected' does not exist", player)
                return@listen
            }
            ReelItem.setFilename(reel, selected.id)
            player.inventoryMenu.broadcastChanges()
        }
        ServerPackets.listen(ShowFileEditPacket.type) { packet, ctx ->
            if (!Permissions.WriteReels.test(ctx.player())) {
                ctx.player().sendSystemMessage(Component.literal("You don't have the permission to write files"))
                return@listen
            }
            val path = FileStorage.SHOWS_DIR.resolve(packet.file)
            val player = ctx.player()
            val server = ctx.server()
            if (path.extension.isBlank()) {
                serverError("Failed to make a show. Missing file extension ('${path}')", player)
                return@listen
            }

            Showbiz.log.debug("Received file edit packet")
            val handler = CoroutineExceptionHandler { context, throwable ->
                serverError(throwable, player)
            }
            val job = CoroutineScope(Dispatchers.IO + handler).launch {
                when (packet.action) {
                    FileAction.Create -> {
                        val audioBytes = serverPlayerUploads.remove(player.id)?.bytes.orEmpty().toByteArray()
                        val result = runCatching {
                            val settings = Settings(
                                outputFormat = "wav",
                                audio = AudioSettings(codec = "pcm_s16le", channels = 2, sampleRate = 44100)
                            )
                            val audioWav = when {
                                WavHeader.isWav(audioBytes) -> audioBytes
                                FFmpeg.localAvailable -> FFmpeg.encode(audioBytes, settings) ?: error("Failed to encode audio bytes to wav: ${FFmpeg.getLastError()}")
                                else -> error("Failed to create a show file. Audio is not using the WAV format. Please install FFMPEG if you want to use other audio formats")
                            }
                            Files.newOutputStream(path).use {
                                RshowFormat().write(it, RawShowData(audio = audioWav))
                            }
                        }
                        server.execute {
                            if (!player.connection.isAcceptingMessages) return@execute
                            result.onSuccess {
                                player.getHeldItem { it.item is ReelItem }
                                    ?.let { ReelItem.setFilename(it, packet.file) }
                                sendShowsToClient(player)
                            }.onFailure { throwable ->
                                sendShowsToClient(player)
                                throw throwable
                            }
                        }
                    }

                    FileAction.Delete -> {
                        Files.deleteIfExists(path)
                        sendShowsToClient(player)
                    }
                }
            }
            job.invokeOnCompletion { throwable ->
                if (throwable == null) return@invokeOnCompletion
                serverError(throwable, player)
            }
        }

        // File uploads
        ServerPackets.listen(FileUploadHeaderPacket.type) { headerPacket, ctx ->
            val player = ctx.player()
            val upload = ServerPlayerFileUpload(headerPacket.file, headerPacket.fileSizeBytes)
            serverPlayerUploads[player.id] = upload
            ServerPlayNetworking.send(player, FileUploadResponsePacket(ServerMessage.Continue, bytesSoFar = upload.getSizeBytes()))
            player.getHeldItem { it.item is ReelItem }?.remove(ModComponents.FileName.type)
        }
        ServerPackets.listen(FileUploadChunkPacket.type) { packet, ctx ->
            val player = ctx.player()
            val upload = serverPlayerUploads[player.id]
            if (upload != null && packet.chunk.isNotEmpty()) upload.bytes.addAll(packet.chunk.toTypedArray())
            val done = (upload?.let { it.getSizeBytes() >= it.maxSizeBytes } ?: true) || packet.chunk.isEmpty()
            val message = if (upload == null) ServerMessage.BuzzOff else if (done) ServerMessage.Done else ServerMessage.Continue
            ServerPlayNetworking.send(player, FileUploadResponsePacket(message, bytesSoFar = upload?.getSizeBytes() ?: 0L))
        }
    }

    fun serverError(text: String, player: ServerPlayer? = null) {
        Showbiz.log.error("SERVER ERROR: $text")
        player?.sendSystemMessage(Component.literal("Server error: $text").withStyle(ChatFormatting.RED))
    }
    fun serverError(throwable: Throwable, player: ServerPlayer? = null) {
        Showbiz.log.error("SERVER ERROR:", throwable)
        player?.sendSystemMessage(Component.literal("Server error: $throwable").withStyle(ChatFormatting.RED))
    }

    fun update(server: MinecraftServer) {
        val key = showWatchService?.poll() ?: return

        var changed = false
        for (event in key.pollEvents()) {
            val path = event.context() as? Path ?: continue
            Showbiz.log.debug("Show file changed: {}", path)
            changed = true
            break
        }
        key.reset()

        if (changed) {
            val shows = fetchShowInfos(recache = true).toCollection(LinkedHashSet())
            server.playerList.players.forEach {
                ServerPlayNetworking.send(it, ShowFileListPacket(toClient = true, files = shows, playerAuthorized = Permissions.WriteReels.test(it)))
            }
        }
    }

    /** Responds to a client's request to send the file */
    fun sendShowsToClient(player: ServerPlayer) {
        val shows = fetchShowInfos(recache = true).toCollection(LinkedHashSet())
        val authorized = Permissions.WriteReels.test(player)
        ServerPlayNetworking.send(player, ShowFileListPacket(toClient = true, files = shows, playerAuthorized = authorized))
    }

    enum class FileAction {
        Create, Delete
    }
}