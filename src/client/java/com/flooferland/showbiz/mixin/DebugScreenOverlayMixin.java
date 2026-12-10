package com.flooferland.showbiz.mixin;

import com.flooferland.showbiz.DebugOverlay;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(DebugScreenOverlay.class)
public class DebugScreenOverlayMixin {
    @Inject(method = "getGameInformation", at = @At("RETURN"), cancellable = true)
    protected void showbiz_getGameInformation(CallbackInfoReturnable<List<String>> cir) {
        var info = cir.getReturnValue();
        info.addAll(DebugOverlay.getGameInformation());
        cir.setReturnValue(info);
    }
}
