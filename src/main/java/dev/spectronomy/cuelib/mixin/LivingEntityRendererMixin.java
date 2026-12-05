package dev.spectronomy.cuelib.mixin;

import dev.spectronomy.cuelib.api.client.CueCamera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** in the shot you see your own name over your head, like everyone else's (vanilla never shows the camera's own) */
@Mixin(LivingEntityRenderer.class)
abstract class LivingEntityRendererMixin {
    //? if >=1.21.2 {
    /*@Inject(method = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;D)Z", at = @At("HEAD"), cancellable = true)
    private void cuelib$ownName(LivingEntity e, double distanceSq, CallbackInfoReturnable<Boolean> cir) {
    *///?} else {
    @Inject(method = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;)Z", at = @At("HEAD"), cancellable = true)
    private void cuelib$ownName(LivingEntity e, CallbackInfoReturnable<Boolean> cir) {
    //?}
        Minecraft mc = Minecraft.getInstance();
        if (e == mc.player && CueCamera.showSelf()) cir.setReturnValue(Minecraft.renderNames() && !e.isInvisible());
        else if (e instanceof Player p && p.getGameProfile().getName().isEmpty()) cir.setReturnValue(false); // a mannequin, no name to show
    }
}
