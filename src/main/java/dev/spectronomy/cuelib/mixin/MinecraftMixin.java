package dev.spectronomy.cuelib.mixin;

import dev.spectronomy.cuelib.api.client.CueCamera;
import dev.spectronomy.cuelib.client.DevAutotest;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** the camera's tick, and no hitting, using, picking, dropping or inventory while it's on. chat still opens. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    @Shadow @Final public Options options;

    @Inject(method = "tick", at = @At("TAIL"))
    private void cuelib$tick(CallbackInfo ci) {
        CueCamera.tick();
        DevAutotest.tick();
    }

    @Inject(method = "handleKeybinds", at = @At("HEAD"))
    private void cuelib$keys(CallbackInfo ci) {
        if (!CueCamera.active()) return;
        while (options.keyDrop.consumeClick()) {}
        while (options.keySwapOffhand.consumeClick()) {}
        while (options.keyInventory.consumeClick()) {}
    }

    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void cuelib$attack(CallbackInfoReturnable<Boolean> cir) { if (CueCamera.active()) cir.setReturnValue(false); }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void cuelib$mine(boolean leftClick, CallbackInfo ci) { if (CueCamera.active()) ci.cancel(); }

    @Inject(method = {"startUseItem", "pickBlock", "pickBlockOrEntity"}, at = @At("HEAD"), cancellable = true)
    private void cuelib$use(CallbackInfo ci) { if (CueCamera.active()) ci.cancel(); }
}
