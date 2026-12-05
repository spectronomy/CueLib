package dev.spectronomy.cuelib.mixin;

import dev.spectronomy.cuelib.api.client.CueCamera;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** the mouse doesn't turn the player while the cue camera is on (and what it moved meanwhile isn't saved up) */
@Mixin(MouseHandler.class)
abstract class MouseHandlerMixin {
    @Shadow private double accumulatedDX, accumulatedDY;

    @Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
    private void cuelib$turn(CallbackInfo ci) { // no args: 1.20.1's turnPlayer has none, later ones take a time
        if (!CueCamera.active()) return;
        accumulatedDX = accumulatedDY = 0;
        ci.cancel();
    }
}
