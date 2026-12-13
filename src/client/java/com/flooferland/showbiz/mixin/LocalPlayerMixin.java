package com.flooferland.showbiz.mixin;

import com.flooferland.showbiz.audio.ShowbizShowAudio;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LocalPlayer.class)
public class LocalPlayerMixin {
    @Inject(method = "getCurrentMood", at = @At("RETURN"), cancellable = true)
    private void showbiz_getCurrentMood(CallbackInfoReturnable<Float> cir) {
        var player = (LocalPlayer) (Object) this;
        var level = player.clientLevel;
        if (level == null) return;

        if (ShowbizShowAudio.INSTANCE.isAudioPlayingNear(level, player)) {
            cir.setReturnValue(0f);
        }
    }
}
