package dev.spectronomy.cuelib.mixin;

import dev.spectronomy.cuelib.scene.Scenes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** nobody gets hurt in a scene. not saved anywhere: it's over the moment they're out */
@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin {
    //? if >=1.21.2 {
    /*@Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
    private void cuelib$shield(net.minecraft.server.level.ServerLevel level, DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
    *///?} else {
    @Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
    private void cuelib$shield(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
    //?}
        if (Scenes.shielded((ServerPlayer) (Object) this, source)) cir.setReturnValue(false);
    }
}
