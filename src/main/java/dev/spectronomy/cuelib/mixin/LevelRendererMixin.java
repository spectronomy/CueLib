package dev.spectronomy.cuelib.mixin;

import dev.spectronomy.cuelib.api.client.CueCamera;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** no block outline in the shot */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
    @Inject(method = {"renderHitOutline", "submitHitOutline"}, at = @At("HEAD"), cancellable = true)
    private void cuelib$outline(CallbackInfo ci) {
        if (CueCamera.active()) ci.cancel();
    }
}
