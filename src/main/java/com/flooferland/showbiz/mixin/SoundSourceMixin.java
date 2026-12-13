package com.flooferland.showbiz.mixin;

import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(SoundSource.class)
public enum SoundSourceMixin {
    SHOWBIZ_SHOW("showbiz_show");
    @Shadow private SoundSourceMixin(String string) {}
}
