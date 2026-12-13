package com.flooferland.showbiz.audio

import com.flooferland.showbiz.Showbiz
import com.flooferland.showbiz.network.packets.PlaybackAudioChunkPacket
import com.flooferland.showbiz.types.FriendlyAudioFormat
import net.minecraft.client.Minecraft
import net.minecraft.sounds.SoundSource
import net.minecraft.world.phys.Vec3
import org.lwjgl.BufferUtils
import org.lwjgl.openal.AL
import org.lwjgl.openal.AL11.*
import org.lwjgl.openal.ALC10.alcGetCurrentContext
import org.lwjgl.openal.EXTEfx.*
import org.lwjgl.openal.EXTSourceRadius

// TODO: Should probably avoid sending stereo audio to this cuz an extra channel means extra network bandwidth
//       OpenAL can only do mono (without exploding)

/** Low-level AL11 audio handling, because Minecraft's built-in audio streaming system is very dumb and undocumented */
class AudioSource(val friendlyFormat: FriendlyAudioFormat, val category: SoundSource, var position: Vec3? = null) {
    val format = run {
        val (bits, stereo, mono) = friendlyFormat.let { Triple(it.sampleBits, it.stereo, it.mono) }
        return@run when (bits) {
            8 if mono -> AL_FORMAT_MONO8
            8 if stereo -> AL_FORMAT_STEREO8
            16 if mono -> AL_FORMAT_MONO16
            16 if stereo -> AL_FORMAT_STEREO16
            else -> error("Unsupported format: $friendlyFormat")
        }
    }

    val paused get() = getState() == AL_PAUSED

    private var source = 0
    private var sourceContext = 0L
    private var lastReceivedChunkId = -1
    private var queuedFrames = 0
    private var lowPassFilter = 0
    private var transmission = 1f

    private fun getState(): Int {
        if (!isValidSource()) return -1
        return handleAL { alGetSourcei(source, AL_SOURCE_STATE) }
    }
    private fun isValidSource() = source != 0 && handleALBasic { alIsSource(source) } && alcGetCurrentContext() == sourceContext

    fun isOpen() = isValidSource()
    fun open() {
        if (isValidSource()) close()
        source = handleAL { alGenSources() }
        sourceContext = handleAL { alcGetCurrentContext() }
        lastReceivedChunkId = -1
        queuedFrames = 0

        if (AL.getCapabilities().ALC_EXT_EFX) {
            lowPassFilter = handleAL { alGenFilters() }
            handleAL { alFilteri(lowPassFilter, AL_FILTER_TYPE, AL_FILTER_LOWPASS) }
            handleAL { alFilterf(lowPassFilter, AL_LOWPASS_GAIN, 1f) }
            handleAL { alFilterf(lowPassFilter, AL_LOWPASS_GAINHF, 1f) }
            handleAL { alSourcei(source, AL_DIRECT_FILTER, lowPassFilter) }
        }
        updateAttenuation()
        updateTransmission()
    }
    fun close() {
        pending.remove(this)
        if (isValidSource()) {
            if (getState() == AL_PLAYING) handleALBasic { alSourcePause(source) }
            handleALBasic { alSourceStop(source) }

            val queued = handleALBasic { alGetSourcei(source, AL_BUFFERS_QUEUED) }
            if (queued > 0) {
                val buffers = BufferUtils.createIntBuffer(queued)
                handleALBasic { alSourceUnqueueBuffers(source, buffers) }
                handleALBasic { alDeleteBuffers(buffers) }
            }

            if (lowPassFilter != 0) {
                handleALBasic { alDeleteFilters(lowPassFilter) }
                lowPassFilter = 0
            }
            handleALBasic { alSourcei(source, AL_BUFFER, 0) }
            handleALBasic { alDeleteSources(source) }
            alGetError()
        }
        lastReceivedChunkId = -1
        source = 0
    }
    fun write(packet: PlaybackAudioChunkPacket) {
        if (!isValidSource()) return
        if (paused) return
        updatePosition()
        updateAttenuation()

        val tickRate = Minecraft.getInstance().level?.tickRateManager()?.tickrate() ?: 20f
        val frameSize = friendlyFormat.sampleBits / 8 * (if (friendlyFormat.stereo) 2 else 1)

        // Checking chunk order
        if (lastReceivedChunkId >= 0) {
            if (packet.chunkId <= lastReceivedChunkId) {
                Showbiz.log.warn("Ignoring stale audio chunk (${packet.chunkId} <= $lastReceivedChunkId)")
                return
            }
            if (packet.chunkId != lastReceivedChunkId + 1) {
                Showbiz.log.debug("Audio chunk gap ($lastReceivedChunkId -> ${packet.chunkId}). Clearing queued chunks")
                clearQueuedBuffers()
            }
        }
        if (packet.chunkId != lastReceivedChunkId + 1) {
            handleALBasic { alSourceStop(source) }
        }
        if (paused) {
            lastReceivedChunkId = packet.chunkId
            return
        }
        lastReceivedChunkId = packet.chunkId

        // Cleaning buffers
        val processedCount = handleAL { alGetSourcei(source, AL_BUFFERS_PROCESSED) }
        if (processedCount > 0) {
            val oldBuffers = BufferUtils.createIntBuffer(processedCount)
            handleAL { alSourceUnqueueBuffers(source, oldBuffers) }
            for (i in 0 until processedCount) queuedFrames -= alGetBufferi(oldBuffers.get(i), AL_SIZE) / frameSize
            handleAL { alDeleteBuffers(oldBuffers) }
        }

        // Pitching with the tick rate
        handleAL { alSourcef(source, AL_PITCH, tickRate / 20f) }

        // Shifting the chunk when a song isn't already playing
        var audio = packet.audioChunk
        if (handleAL { alGetSourcei(source, AL_BUFFERS_QUEUED) } <= 0) {
            val bits = friendlyFormat.sampleBits
            val frames = (packet.lead * packet.format.sampleRate).toInt()
            audio = if (frames >= 0) {
                // 8 bit PCM silence is 128
                ByteArray(frames * frameSize) { if (bits == 8) 128.toByte() else 0 } + audio
            } else {
                audio.copyOfRange(minOf(-frames * frameSize, audio.size), audio.size)
            }
        }
        if (audio.isEmpty()) return

        // Creating a new buffer
        val newBufId = handleAL { alGenBuffers() }
        val data = BufferUtils.createByteBuffer(audio.size)
            .put(audio)
            .flip()
        handleAL { alBufferData(newBufId, format, data, packet.format.sampleRate) }

        // Sets the buffer
        // !! Will fail if the window is resized, for whatever reason, so manual error handling re-creates the source and everything.
        if (alGetError() != AL_NO_ERROR) {
            source = 0
            open()
            return
        }

        handleAL { alSourceQueueBuffers(source, newBufId) }
        queuedFrames += audio.size / frameSize
        if (getState() != AL_PLAYING) pending.add(this)
    }
    fun pause() {
        if (!isValidSource()) return
        if (getState() == AL_PLAYING) {
            handleAL { alSourcePause(source) }
        }
    }
    fun resume() {
        if (!isValidSource()) return
        if (getState() == AL_PAUSED) {
            handleAL { alSourcePlay(source) }
        }
    }

    fun tick() {
        val player = Minecraft.getInstance()?.gameRenderer?.mainCamera?.position ?: return
        if (isValidSource()) {
            handleALBasic { alListener3f(AL_POSITION, player.x.toFloat(), player.y.toFloat(), player.z.toFloat()) }
            updatePosition()
            updateAttenuation()
            updateTransmission()
        }
    }

    fun setTransmission(transmission: Float) {
        this.transmission = transmission
        updateTransmission()
    }

    private fun updateAttenuation() {
        if (!isValidSource()) return

        val maxGain = Minecraft.getInstance()?.soundManager?.soundEngine?.getVolume(category) ?: 1f

        handleAL { alDistanceModel(AL_LINEAR_DISTANCE_CLAMPED) }
        handleAL { alSourcef(source, AL_ROLLOFF_FACTOR, 8f) }
        handleAL { alSourcef(source, AL_REFERENCE_DISTANCE, 15f) }
        handleAL { alSourcef(source, AL_MAX_DISTANCE, 96f) }  // WHY THE FUCK IS THIS BACKWARDS
        handleAL { alSourcef(source, AL_MAX_GAIN, maxGain) }
        handleAL { alSourcef(source, AL_MIN_GAIN, 0f) }
        handleAL { alSourcei(source, AL_LOOPING, AL_FALSE) }

        if (AL.getCapabilities().AL_EXT_SOURCE_RADIUS)
            handleAL { alSourcef(source, EXTSourceRadius.AL_SOURCE_RADIUS, 4.0f) }
    }
    private fun updatePosition() {
        if (!isValidSource()) return

        val pos = position
        if (pos != null) {
            handleAL { alSourcei(source, AL_SOURCE_RELATIVE, AL_FALSE) }
            handleAL { alSource3f(source, AL_POSITION, pos.x.toFloat(), pos.y.toFloat(), pos.z.toFloat()) }
        } else {
            handleAL { alSourcei(source, AL_SOURCE_RELATIVE, AL_TRUE) }
            handleAL { alSource3f(source, AL_POSITION, 0F, 0F, 0F) }
        }
    }
    private fun updateTransmission() {
        if (!isValidSource()) return

        if (!AL.getCapabilities().ALC_EXT_EFX) {
            handleAL { alSourcef(source, AL_GAIN, transmission) }
            return
        }
        if (lowPassFilter != 0) {
            val gain = (0.1f + transmission)
            handleAL { alFilterf(lowPassFilter, AL_LOWPASS_GAIN, gain.coerceIn(0f, 1f)) }
            handleAL { alFilterf(lowPassFilter, AL_LOWPASS_GAINHF, gain.coerceIn(0f, 1f)) }
            handleAL { alSourcei(source, AL_DIRECT_FILTER, lowPassFilter) }
        }
    }
    private fun clearQueuedBuffers() {
        pending.remove(this)
        queuedFrames = 0
        if (!isValidSource()) return

        handleALBasic { alSourceStop(source) }

        val queued = handleALBasic { alGetSourcei(source, AL_BUFFERS_QUEUED) }
        if (queued > 0) {
            val buffers = BufferUtils.createIntBuffer(queued)
            handleALBasic { alSourceUnqueueBuffers(source, buffers) }
            handleALBasic { alDeleteBuffers(buffers) }
        }
    }

    private fun <T> handleALBasic(block: () -> T): T = handleAL(logOnly = true, block)
    private fun <T> handleAL(logOnly: Boolean = false, block: () -> T): T {
        val res = block()
        val error = checkAlError()
        if (error != null && !logOnly) {
            if (isValidSource())
                close()
        }
        return res
    }

    private fun checkAlError(): String? {
        val error = alGetError()
        if (error == AL_NO_ERROR) return null
        val stack = Thread.currentThread().stackTrace.slice(3..7).joinToString("\n")
        val formatted = formatAlError(error)
        Showbiz.log.error("OpenAL error \"$formatted\": $stack")
        return formatted
    }

    private fun formatAlError(error: Int) = when (error) {
        AL_NO_ERROR -> "No error"
        AL_INVALID -> "Invalid"
        AL_INVALID_OPERATION -> "Invalid operation"
        AL_INVALID_ENUM -> "Invalid enum"
        AL_INVALID_NAME -> "Invalid name"
        AL_INVALID_VALUE -> "Invalid value"
        AL_OUT_OF_MEMORY -> "Out of memory"
        else -> "OpenAL error ID '$error'"
    }

    companion object {
        val pending = mutableListOf<AudioSource>()
        fun startPending() {
            val ready = pending.filter { it.isValidSource() && it.getState() != AL_PLAYING }
            pending.clear()
            if (ready.isEmpty()) return
            val sources = BufferUtils.createIntBuffer(ready.size).apply {
                ready.forEach { put(it.source) }
                flip()
            }
            alSourcePlayv(sources)
            alGetError()
        }
    }
}
