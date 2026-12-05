package dev.spectronomy.cuelib.mixin;

import dev.spectronomy.cuelib.api.client.CueCamera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** no hands floating in front of the cue camera (shader packs draw the hands through here too) */
//? if >=26.3 {
/*@Mixin(net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer.class)
*///?} else
@Mixin(net.minecraft.client.renderer.ItemInHandRenderer.class)
abstract class ItemInHandRendererMixin {
    @Inject(method = {"renderHandsWithItems", "submitHandsWithItems"}, at = @At("HEAD"), cancellable = true)
    private void cuelib$hands(CallbackInfo ci) {
        if (CueCamera.active()) ci.cancel();
    }
}
