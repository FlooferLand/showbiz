package com.flooferland.showbiz.types

import com.flooferland.bizlib.bits.MoveType
import com.flooferland.showbiz.Showbiz
import com.flooferland.showbiz.ShowbizClient
import com.flooferland.showbiz.registry.ModBlockTags
import com.flooferland.showbiz.registry.ModSounds
import com.flooferland.showbiz.show.BitId
import com.flooferland.showbiz.utils.Extensions.closestBlockPos
import com.flooferland.showbiz.utils.Extensions.equalApprox
import com.flooferland.showbiz.utils.lerp
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.client.resources.sounds.SoundInstance
import net.minecraft.sounds.SoundSource
import net.minecraft.util.Mth.clamp
import java.util.*

class BotSoundHandler : IBotAttachment {
    private data class BitState(var value: Double, var bitOn: Boolean, var sound: SoundInstance? = null)
    private val lastBits = WeakHashMap<IBot, MutableMap<BitId, BitState>>()

    override fun tick(bot: IBot) {
        if (!Showbiz.config.audio.playPneumaticSounds) return
        val mc = Minecraft.getInstance() ?: return
        val player = mc.player ?: return
        val random = player.clientLevel?.random ?: return
        val soundManager = mc.soundManager ?: return

        val addonBot = ShowbizClient.bots[bot.botId] ?: return
        val level = bot.botLevel as? ClientLevel ?: return
        val pos = bot.botPos?.add(0.0, -0.5, 0.0) ?: return
        val show = bot.show?.data ?: return
        val bitmapBits = addonBot.bitmap.bits[show.mapping] ?: return
        /*if (!show.playing) {
            lastBits.remove(bot)
            return
        }*/
        val states = lastBits.getOrPut(bot) { mutableMapOf() }

        val threshold = 0.3
        val minVolume = 0.003
        val maxVolume = 0.02
        val maxDistance = 25.0

        val soundDampened = bot.botPos?.closestBlockPos()?.below()?.let { pos ->
            level.getBlockState(pos)?.let { state ->
                state.tags.anyMatch { ModBlockTags.SoundDampening.matches(it) }
            }
        } ?: false

        // Player distance
        val playerDist = (player.distanceToSqr(pos) / maxDistance).coerceIn(0.0, 1.0)
        val playerDistMul = lerp(maxVolume, minVolume, playerDist)
        if (playerDist > maxDistance) {
            lastBits.clear()
            return
        }

        // Playing audio
        for ((bit, data) in bitmapBits) {
            if (data.type == MoveType.Effect) continue

            val bitOn = show.signal.frameHas(bit)
            val targetState = if (bitOn) 1.0 else 0.0
            val state = states[bit] ?: BitState(targetState, bitOn)
            val value = lerp(state.value, targetState, 0.5)

            if (!state.value.equalApprox(value, threshold) && (state.sound?.let { !soundManager.isActive(it) } ?: true || state.bitOn != bitOn)) {
                val sound = if (bitOn) ModSounds.PneumaticFire else ModSounds.PneumaticRelease
                val flow = data.flow?.flowIn?.toFloat()?.coerceIn(0.2f, 1.0f) ?: 0.5f
                val pitch = (0.2f + flow) * if (soundDampened) 0.5f else 1.0f
                val volume = (flow * playerDistMul) * if (soundDampened) 0.5f else 1.0f

                if (volume > minVolume) {
                    state.sound = SimpleSoundInstance(
                        sound.event,
                        SoundSource.BLOCKS,
                        clamp(volume, minVolume, maxVolume).toFloat(),
                        pitch * (0.5f + random.nextFloat()).coerceIn(0.96f, 1.04f),
                        random,
                        pos.x, pos.y, pos.z
                    ).also { soundManager.play(it) }
                }
            }

            state.bitOn = bitOn
            state.value = value
            states[bit] = state
        }
    }
}