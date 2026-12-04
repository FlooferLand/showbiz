package com.flooferland.showbiz.blocks.entities

import com.flooferland.showbiz.Permissions
import com.flooferland.showbiz.Permissions.Companion.mayInteractWith
import com.flooferland.showbiz.Showbiz
import com.flooferland.showbiz.blocks.ReelToReelBlock.Companion.PLAYING
import com.flooferland.showbiz.items.ReelItem
import com.flooferland.showbiz.network.packets.ShowPlaybackStatePacket
import com.flooferland.showbiz.registry.ModBlocks
import com.flooferland.showbiz.registry.ModSounds
import com.flooferland.showbiz.show.BitIdArray
import com.flooferland.showbiz.show.ShowData
import com.flooferland.showbiz.show.SignalFrame
import com.flooferland.showbiz.show.bitIdArrayOf
import com.flooferland.showbiz.types.AmbientEventPlayer
import com.flooferland.showbiz.types.FriendlyAudioFormat.Companion.toFriendly
import com.flooferland.showbiz.types.connection.ConnectionManager
import com.flooferland.showbiz.types.connection.IConnectable
import com.flooferland.showbiz.types.connection.PortDirection
import com.flooferland.showbiz.types.connection.data.*
import com.flooferland.showbiz.types.modelpart.IModelPartInteractable
import com.flooferland.showbiz.types.modelpart.ModelPartManager
import com.flooferland.showbiz.types.updateindicator.DevUpdateIndicator
import com.flooferland.showbiz.types.updateindicator.IDevUpdateIndicator
import com.flooferland.showbiz.utils.AudioUtils
import com.flooferland.showbiz.utils.Extensions.applyChange
import com.flooferland.showbiz.utils.Extensions.getBooleanOrNull
import com.flooferland.showbiz.utils.Extensions.getDoubleOrNull
import com.flooferland.showbiz.utils.Extensions.getNearbyPlayers
import com.flooferland.showbiz.utils.Extensions.getPlayersTracking
import com.flooferland.showbiz.utils.Extensions.markDirtyNotifyAll
import com.flooferland.showbiz.utils.Extensions.notifyPermissionError
import com.flooferland.showbiz.utils.Extensions.secsToTicks
import com.flooferland.showbiz.utils.Extensions.toShortString
import com.flooferland.showbiz.utils.Extensions.toTicks
import com.flooferland.showbiz.utils.Sounds
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking
import net.minecraft.ChatFormatting
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.HolderLookup
import net.minecraft.core.NonNullList
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.chat.Component
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.Container
import net.minecraft.world.ContainerHelper
import net.minecraft.world.WorldlyContainer
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import javax.sound.sampled.AudioFormat
import kotlin.math.abs
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Main block responsible for reading and writing shows.
 * Writing a detailed spec since I'm gonna need to rewrite this at some point.
 * Functionality:
 * - Players and external sources should be able to insert in a reel into it
 * - Players should be able to pause/unpause playback
 * - Shows should unload automatically to clean up memory after the reel-to-reel hasn't been touched by a player in a while
 * - Hoppers should be able to pull reels out when a show isn't playing, and when a show has just finished
 * - Should emit a redstone signal specifically out of its side directions while a show is playing (not top/bottom)
 * - Should allow for programming shows when it receives data through it's `show` input
 * - Should display a working real-time VU meter
 */
class ReelToReelBlockEntity(pos: BlockPos, blockState: BlockState) : BlockEntity(ModBlocks.ReelToReel.entityType!!, pos, blockState), IConnectable, WorldlyContainer, IModelPartInteractable, IDevUpdateIndicator {
    override val connectionManager = ConnectionManager(this)
    val show = connectionManager.port("show", PackedShowData(), PortDirection.Both, autoUseReceived = false) { received ->
        recordQueue.add(received.signal.clone())
    }
    val audio = connectionManager.port("audio", PackedAudioData(), PortDirection.Out)
    val video = connectionManager.port("video", PackedVideoData(), PortDirection.Out)
    val showSelect = connectionManager.port("select", PackedControlData(), PortDirection.In) { data ->
        val level = level as? ServerLevel ?: return@port
        val reelToReel = this@ReelToReelBlockEntity

        val id = data.readShowSelect() ?: return@port
        val container = getNearbyContainer() ?: return@port
        if (id >= container.containerSize) return@port
        val containerStack = container.getItem(id)
            .also { if (it.item !is ReelItem) return@port }

        if (reelToReel.canPlaceItemThroughFace(0, containerStack, null)) {
            val stack = container.removeItem(id, 1)
            reelToReel.setItem(0, stack)
        }
    }

    val unloadTime: Long
        get() = if (showData.loading) -1L else 40.seconds.toTicks()

    val aFrameMs: Int
        get() = 200
    val aBufferSize: Int
        get() {
            val format = showData.format ?: showData.targetFormat
            val frames = (format.sampleRate * aFrameMs / 1_000f).toInt()
            return frames * format.frameSize
        }
    val endTime: Double
        get() = showData.endTime

    public var recording: Boolean = false
    public var showData: ShowData = ShowData(this)
    public val signal = SignalFrame()

    var loudness = 0f
        public get private set
    var seek = 0.0
        public get private set
    var playing = false
        public get private set
    var paused = false
        public get private set
    var hasFinished = false
        public get private set

    var clientSeek = 0.0
    var clientLoudness = 0f

    private val fps = 60  // Tied to rshw
    private var seekInt = 0
    private var lastVideoFrameIndex = 0
    private val recordQueue = mutableListOf<SignalFrame>()
    private var lastPlaybackNanos = 0L
    private var lastPlaybackClockEpoch = playbackClockEpoch
    private var ticksSinceInteract = 0L  // Used for unloading shows on inactivity

    override val devUpdateIndicator = DevUpdateIndicator(this) {
        pos(0.75, 0.25, 0.7)
    }
    override val modelPartInstance = ModelPartManager.create(this, ModBlocks.ReelToReel) {
        addPart("record", Vec3(-0.28, 0.35, -0.2), Vec3(0.08, 0.08, 0.13))
        addPart("seek_backward", Vec3(-0.22, 0.13, -0.2), Vec3(0.2, 0.2, 0.15))
        addPart("seek_forward", Vec3(-0.05, 0.13, -0.2), Vec3(0.2, 0.2, 0.15))
    }
    private var shouldUpdateState = false
    private var shouldUpdateNbt = false
    private var audioBytesWritten = 0
    private var inputItem: ItemStack = ItemStack.EMPTY

    val ambient = AmbientEventPlayer(this, ModSounds.AmbientArtifact) {
        every(10.minutes to 6.hours)
        trigger { (isCave() || isSpookerNear()) && !showData.isLoaded && !playing }
        update {
            seek += 0.1
            setDirty(updateNbt = true)
            getSpookers().forEach { it.strangeEvent = 2.secsToTicks().toInt() }
        }
        end {
            seek = 0.0
            setDirty(updateNbt = true)
            getSpookers().forEach { it.strangeEvent = 0 }
        }
    }

    fun tick() {
        val level = level ?: return
        modelPartInstance.tick(level, blockPos, blockState)
        ambient.tick()
        if (shouldUpdateState || shouldUpdateNbt) {
            updateState()
        }

        // Unloading inactive shows
        if (level is ServerLevel) {
            if (showData.isLoaded && ticksSinceInteract > unloadTime) {
                Showbiz.log.info("Unloaded show (${blockPos.toShortString()}) out of inactivity")
                showData.unload()
                resetInactivity()
                markDirtyNotifyAll()
                return
            }
            ticksSinceInteract += 1
        }

        // Loading the show
        if (showData.isLoaded && !inputItem.isEmpty && showData.isEmpty() && playing && !level.isClientSide) {
            val seek = seek
            loadShow(inputItem) { data ->
                if (data != null) applyChange(true) {
                    setPlaying(true)
                    seekTo(seek)
                }
            }
        }

        // Client-side loading
        if (showData.loading && showData.isLoaded) {
            showData.loading = false
        }

        // Playback stuff
        if (playing && !paused) {
            val now = System.nanoTime()
            val epoch = playbackClockEpoch

            if (lastPlaybackNanos != 0L && lastPlaybackClockEpoch == epoch) {
                val elapsed = (now - lastPlaybackNanos) / 1_000_000_000.0
                val nextSeek = seek + elapsed
                seek = if (level.isClientSide) nextSeek else nextSeek.coerceAtMost(endTime)
            }

            lastPlaybackNanos = now
            lastPlaybackClockEpoch = epoch
            seekInt = (seek * fps).toInt()
        } else {
            lastPlaybackNanos = 0L
            lastPlaybackClockEpoch = playbackClockEpoch
        }
        if (level.isClientSide) return

        val runningShow = (playing || recording) && !showData.isNotLoaded()
        val passthrough = recordQueue.isNotEmpty()
        if (!runningShow && !passthrough) return

        // Signal
        run {
            val frame = if (runningShow) showData.signal.getOrNull(seekInt) ?: bitIdArrayOf() else bitIdArrayOf()
            if (passthrough) {
                val mergedBits = mutableSetOf<UShort>()
                frame.forEach { mergedBits.add(it) }
                recordQueue.forEach { frame ->
                    frame.forEach { mergedBits.add(it) }
                }

                val newFrame = BitIdArray(mergedBits.size)
                mergedBits.forEachIndexed { i, bit -> newFrame[i] = bit }

                if (recording) {
                    // Extending the show file if the player keeps recording
                    if (seekInt >= showData.signal.size) {
                        for (i in showData.signal.size..seekInt) {
                            showData.signal.add(bitIdArrayOf())
                        }
                    }
                    // Writing to the show
                    // TODO: Properly fix it skipping frames due to Minecraft's 20 ticks and RR Engine's 60 ticks not matching
                    for (i in -2..0) {
                        showData.signal[(seekInt + i).coerceAtLeast(0)] = newFrame
                    }
                }
                recordQueue.clear()
                signal.set(newFrame)
            } else {
                signal.set(frame)
            }

            val outMapping = if (runningShow && !showData.mapping.isNullOrEmpty()) showData.mapping else show.dataReceived.mapping
            val outPlaying = playing || show.dataReceived.playing
            show.data.playing = outPlaying
            show.data.mapping = outMapping
            show.data.signal.set(signal)
            show.send()
        }

        if (runningShow) run {
            resetInactivity()

            // Audio
            val format = showData.format ?: return@run
            val frameSize = format.frameSize
            val targetBytes = (seek * format.sampleRate * frameSize).toInt()
            val lookaheadBytes = format.sampleRate.toInt() * frameSize / 2

            run { // Loudness
                val windowBytes = ((format.sampleRate * 0.03).toInt() * frameSize).coerceAtLeast(frameSize)
                val nextLoudness = AudioUtils.volumePeak(
                    showData.audio,
                    format.toFriendly(),
                    targetBytes,
                    targetBytes + windowBytes
                )
                if (abs(nextLoudness - loudness) > 0.05f) {
                    loudness = nextLoudness
                    setDirty(updateNbt = false)
                }
            }

            val earliestBytes = ((targetBytes - lookaheadBytes).coerceAtLeast(0) / frameSize) * frameSize
            if (audioBytesWritten < earliestBytes) {
                audioBytesWritten = earliestBytes
                audio.sendTrigger(PackedAudioData.Action.Stop)
            }

            if (audioBytesWritten < targetBytes + lookaheadBytes && audioBytesWritten < showData.audio.size) {
                var toWrite = aBufferSize
                toWrite -= toWrite % frameSize

                val remain = showData.audio.size - audioBytesWritten
                if (toWrite > remain) toWrite = remain

                if (toWrite > 0) {
                    val chunk = showData.audio.copyOfRange(
                        audioBytesWritten,
                        audioBytesWritten + toWrite
                    )
                    sendChunk(chunk, audioBytesWritten)
                    audioBytesWritten += toWrite
                }
            }

            // Video
            val stream = showData.video
            if (stream != null) {
                val fps = stream.output.fps
                val videoFrameIndex = (seek * fps).toInt()

                if (videoFrameIndex != lastVideoFrameIndex) {
                    val skippedFrames = (videoFrameIndex - lastVideoFrameIndex - 1).coerceAtLeast(0)
                    repeat(skippedFrames) { stream.nextFrame() }

                    val raw = stream.nextFrame()
                    if (raw != null) {
                        video.data.bytes = raw
                        video.data.width = stream.output.width
                        video.data.height = stream.output.height
                        video.data.timestamp = System.nanoTime()
                        video.send()
                        lastVideoFrameIndex = videoFrameIndex
                    }
                }
            }

            // Setting playing to false when the show ends
            if (seek >= endTime && !recording && endTime > 0.0) {
                setPlaying(false)
                showData.unload()
                hasFinished = true
                markDirtyNotifyAll()
            }
        }

        // Saving the seek every once in a while
        if (runningShow && level.gameTime % 5.secsToTicks() == 0L) {
            level.blockEntityChanged(blockPos)
        }
    }

    override fun setRemoved() {
        super.setRemoved()
        modelPartInstance.kill()
        ambient.remove()
        if (level is ServerLevel) {
            showData.unload()
        }
    }

    private fun sendChunk(chunk: ByteArray, startIndex: Int) {
        val showFormat = showData.format ?: return

        // Sending the packet
        with (audio.data) {
            bytes = chunk
            format.sampleRate = showFormat.sampleRate.toInt()
            format.sampleBits = showFormat.sampleSizeInBits
            format.stereo = showFormat.channels == 2
            format.signed = showFormat.encoding == AudioFormat.Encoding.PCM_SIGNED
            format.bigEndian = showFormat.isBigEndian

            chunkId++
            lead = startIndex.toDouble() / (showFormat.sampleRate * showFormat.frameSize) - seek
        }
        audio.send()
    }

    // region | Playback
    fun setPlaying(playing: Boolean) {
        if (this.playing == playing) return
        this.playing = playing
        if (playing && showData.isNotLoaded() && !inputItem.isEmpty) {
            loadShow(inputItem) { setPlaying(true) }
            return
        }

        if (!playing) {
            resetPlayback()
        } else if (paused) {
            setPaused(false)
        }
        if (!playing || paused) {
            loudness = 0f
        }

        show.send(PackedShowData(playing, signal, showData.mapping))
        audio.sendTrigger(if (playing) PackedAudioData.Action.None else PackedAudioData.Action.Stop)
        resetInactivity()
        setDirty(updateNbt = true)
        lastPlaybackNanos = 0
    }
    fun setPaused(paused: Boolean) {
        if (this.paused == paused) return
        this.playing = !paused
        this.paused = paused
        if (!paused && showData.isNotLoaded() && !inputItem.isEmpty) {
            loadShow(inputItem) { setPaused(false) }
            return
        } else if (paused) {
            // Should signal data reset when paused? idk
            // sendConnectionReset()
        }

        show.send(PackedShowData(playing, signal, showData.mapping))
        audio.sendTrigger(if (paused) PackedAudioData.Action.Pause else PackedAudioData.Action.Unpause)
        resetInactivity()
        setDirty(updateNbt = true)
        lastPlaybackNanos = 0
    }
    fun seekTo(seconds: Double) {
        seek = seconds.coerceIn(0.0, endTime)
        seekInt = (seek * fps).toInt()
        lastPlaybackNanos = 0L

        showData.format?.let { format ->
            val alignedBytes = (seek * format.sampleRate).toLong() * format.frameSize
            audioBytesWritten = alignedBytes.coerceIn(0L, showData.audio.size.toLong()).toInt()
        }

        showData.video?.let { lastVideoFrameIndex = (seek * it.output.fps).toInt() - 1 }
        showData.video?.seek(seek.seconds)
        audio.sendTrigger(PackedAudioData.Action.Stop)
        resetInactivity()
        setDirty(updateNbt = true)
    }

    /**
     * Fix for bots and spotlights holding their positions after a show ends/pauses.
     * This function is kinda a workaround, I don't know what bug actually caused this to be needed in the first place
     */
    fun sendConnectionReset() {
        show.data.signal.reset()
        show.data.playing = false
        show.send()

        video.data.bytes = byteArrayOf()
        video.data.width = 0
        video.data.height = 0
        video.data.timestamp = System.nanoTime()
        video.send()
    }

    fun resetPlayback() {
        seek = 0.0
        seekInt = 0
        audioBytesWritten = 0
        lastPlaybackNanos = 0
        audio.data.clear()
        if (playing) setPlaying(false)
        recordQueue.clear()
        hasFinished = false
        signal.reset()
        sendConnectionReset()
        lastVideoFrameIndex = 0
        showData.videoInputInfo = null
        showData.video?.let {
            video.data.tempReset()
            video.send()
            it.close()
        }
        showData.video = null
        setDirty(updateNbt = true)
    }
    /** Client-side only !! */
    fun clientApplyPlaybackState(packet: ShowPlaybackStatePacket) {
        playing = packet.playing
        paused = packet.paused
        seek = packet.seek
        loudness = packet.loudness
        lastPlaybackNanos = 0L
    }
    // endregion

    fun setDirty(updateNbt: Boolean) {
        shouldUpdateState = true
        if (updateNbt)
            shouldUpdateNbt = true
    }

    fun updateState() {
        resetInactivity()
        val level = level as? ServerLevel ?: return

        // Updating the NBT
        if (shouldUpdateNbt) {
            val state = blockState.setValue(PLAYING, playing && !paused)
            setChanged()
            level.sendBlockUpdated(blockPos, blockState, state, Block.UPDATE_ALL)
            level.setBlockAndUpdate(blockPos, state)
            shouldUpdateNbt = false
        }

        for (player in level.getPlayersTracking(this)) {
            val state = ShowPlaybackStatePacket(blockPos, playing = playing, paused = paused, seek = seek, loudness = loudness)
            ServerPlayNetworking.send(player, state)
        }
        shouldUpdateState = false
    }

    fun resetInactivity() {
        ticksSinceInteract = 0L
    }

    override fun getInteractionMapping() = mapOf(
        "record" to 0,
        "seek_backward" to 1,
        "seek_forward" to 2,
    )

    override fun getNameMapping() = mapOf(
        0 to if (recording) "Stop recording" else "Start recording",
        1 to "Rewind",
        2 to "Skip",
    )

    override fun onInteract(key: Int, level: Level, player: Player) {
        val player = player as? ServerPlayer ?: return
        val sounds = Sounds.serverPlayer(player)
        resetInactivity()
        when (key) {
            0 -> { // Record
                // TODO: Prevent users from accidentally hitting record because it is VERY annoying
                if (player.mayInteractWith(this) && Permissions.WriteReels.test(player)) {
                    applyChange(true) {
                        if (recording) {
                            recording = false
                            showData.saveToDisk(player)
                            sounds.exit()
                        } else if (playing) {
                            if (show.readListeners().none { id -> id.grabConnectable(level) is ProgrammerBlockEntity }) {
                                player.displayClientMessage(
                                    Component.literal("WARNING: Your programmer isn't connected!").withStyle(ChatFormatting.YELLOW),
                                    true
                                )
                                sounds.bad()
                                return@applyChange
                            }
                            recording = true
                            sounds.enter()
                        } else {
                            player.displayClientMessage(Component.literal("Recording is only allowed during playback!"), true)
                            sounds.bad()
                        }
                    }
                } else {
                    player.notifyPermissionError(Permissions.WriteReels)
                    sounds.bad()
                }
            }
            1, 2 -> {  // Seek
                if (!showData.isLoaded) return
                val seekSecs = if (player.isCrouching) 3 else 10
                val mul = if (key == 1) -1 else 1
                seekTo(seek + (seekSecs * mul))

                val text = Component.literal(seek.seconds.toShortString())
                    .append(Component.literal(" / ").withStyle(ChatFormatting.GRAY))
                    .append(Component.literal(endTime.seconds.toShortString()))
                player.displayClientMessage(text, true)
                sounds.click()
            }
        }
    }

    override fun setLevel(level: Level) {
        super.setLevel(level)
        if (level.isClientSide) {
            clientSeek = seek * 200.0
        }
    }

    override fun saveAdditional(tag: CompoundTag, registries: HolderLookup.Provider) {
        super.saveAdditional(tag, registries)
        devUpdateIndicator.saveAdditional()

        // Saving other stuff
        tag.putBoolean("playing", playing)
        tag.putBoolean("paused", paused)
        tag.putBoolean("recording", recording)
        tag.putBoolean("finished", hasFinished)
        tag.putDouble("seek", seek)
        connectionManager.save(tag)
        showData.saveNBT(tag)

        // Saving the inventory
        NonNullList.create<ItemStack>().also { items ->
            items.add(inputItem)
            ContainerHelper.saveAllItems(tag, items, true, registries)
        }
    }

    override fun loadAdditional(tag: CompoundTag, registries: HolderLookup.Provider) {
        super.loadAdditional(tag, registries)
        devUpdateIndicator.loadAdditional()

        // Loading other stuff
        playing = tag.getBooleanOrNull("playing") ?: false
        paused = tag.getBooleanOrNull("paused") ?: false
        recording = tag.getBooleanOrNull("recording") ?: false
        hasFinished = tag.getBooleanOrNull("finished") ?: false
        seek = tag.getDoubleOrNull("seek") ?: 0.0
        connectionManager.load(tag)
        showData.loadNBT(tag)

        // Loading the inventory
        // I have absolutely no idea why this works but touching it breaks it in some form of way
        inputItem = ItemStack.EMPTY
        NonNullList.create<ItemStack>().also { items ->
            items.add(inputItem)
            ContainerHelper.loadAllItems(tag, items, registries)
            inputItem = items.getOrNull(0)?.takeUnless { it.isEmpty }
                ?: showData.name?.let { ReelItem.makeItem(it) }  // Pre-0.6.0 shows that were loaded up
                ?: ItemStack.EMPTY
        }
    }

    override fun getUpdateTag(registries: HolderLookup.Provider): CompoundTag? {
        val tag = super.getUpdateTag(registries)
        saveAdditional(tag, registries)
        return tag
    }

    override fun getUpdatePacket(): ClientboundBlockEntityDataPacket =
        ClientboundBlockEntityDataPacket.create(this)

    fun loadShow(stack: ItemStack, block: (ShowData?) -> Unit) {
        val filename = ReelItem.getFilename(stack) ?: return
        if (!showData.loading) resetPlayback() else return

        inputItem = stack
        showData.loading = true
        resetInactivity()
        markDirtyNotifyAll()

        if (level !is ServerLevel) return
        showData.load(filename) { data, err ->
            val level = level as? ServerLevel ?: return@load
            if (err != null) {
                val nearby = level.getNearbyPlayers(AABB.ofSize(blockPos.center, 12.0, 12.0, 12.0))
                nearby.forEach { it.displayClientMessage(err, true) }
            }
            block(data)
            resetInactivity()
            markDirtyNotifyAll()
            setDirty(updateNbt = true)
        }
    }

    // region | Container
    fun getNearbyContainer() =
        arrayOf(blockPos.north(), blockPos.east(), blockPos.west(), blockPos.south())
            .mapNotNull { level?.getBlockEntity(it) as? Container }
            .firstOrNull { it !is ReelToReelBlockEntity }
    override fun getContainerSize() = 1
    override fun getMaxStackSize() = 1
    override fun canPlaceItem(slot: Int, stack: ItemStack): Boolean {
        return (slot < containerSize) && stack.item is ReelItem
    }
    override fun isEmpty() = inputItem.isEmpty
    override fun getItem(slot: Int): ItemStack {
        if (slot != 0) return ItemStack.EMPTY
        return inputItem.copy()
    }
    override fun removeItem(slot: Int, amount: Int): ItemStack {
        if (slot != 0 || amount < 1) return ItemStack.EMPTY
        if (!isEmpty || playing || showData.isLoaded) {
            setPlaying(false)
            showData.unload()
        }
        val pastItem = inputItem.copyAndClear()
        markDirtyNotifyAll()
        return pastItem
    }
    override fun removeItemNoUpdate(slot: Int) =
        removeItem(slot, 1)
    override fun setItem(slot: Int, stack: ItemStack) {
        if (slot != 0) return
        if (stack.isEmpty) {
            removeItem(slot, 1)
            return
        }
        if (showData.loading) return
        if (stack.item is ReelItem && !ItemStack.isSameItemSameComponents(stack, inputItem)) {
            resetPlayback()
            inputItem = stack
            level?.let { Sounds.block(it, blockPos).play(ModSounds.ReelEnter.event, volume = 0.5f) }
            loadShow(stack) { data ->
                if (data != null) {
                    applyChange(true) { setPlaying(true) }
                }
            }
        }
    }
    override fun stillValid(player: Player): Boolean =
        Container.stillValidBlockEntity(this, player)
    override fun clearContent() {
        applyChange(true) {
            removeItem(0, 1)
            showData.unload()
            resetPlayback()
        }
    }
    override fun getSlotsForFace(side: Direction) = intArrayOf(0)
    override fun canPlaceItemThroughFace(index: Int, stack: ItemStack, direction: Direction?): Boolean {
        return stack.item is ReelItem && inputItem.isEmpty
    }
    override fun canTakeItemThroughFace(index: Int, stack: ItemStack, direction: Direction): Boolean {
        return !inputItem.isEmpty && !playing && hasFinished
    }
    // endregion

    companion object {
        @Volatile var playbackClockEpoch = 0L
    }
}