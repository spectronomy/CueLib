package dev.spectronomy.cuelib.mixin;

import dev.spectronomy.cuelib.api.client.CueCamera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** toasts wait while the cue camera is on: their clock stands still too, so they show up afterwards */
//? if >=1.21.2 {
/*@Mixin(net.minecraft.client.gui.components.toasts.ToastManager.class)
*///?} else
@Mixin(net.minecraft.client.gui.components.toasts.ToastComponent.class)
abstract class ToastComponentMixin {
    // up to 1.21.1 a toast's clock only runs while it's drawn, later it runs in update. from 26.1 drawing is
    // extractRenderState: without it a toast that's already up stays frozen on screen for the whole scene
    @Inject(method = {"render", "update", "extractRenderState"}, at = @At("HEAD"), cancellable = true)
    private void cuelib$toasts(CallbackInfo ci) {
        if (CueCamera.active()) ci.cancel();
    }
}
