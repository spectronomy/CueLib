package dev.spectronomy.cuelib.mixin;

import dev.spectronomy.cuelib.api.client.CueCamera;
import net.minecraft.client.player.KeyboardInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** the keys don't walk, jump or sneak while the cue camera is on */
@Mixin(KeyboardInput.class)
//? if >=1.21.2 {
/*abstract class KeyboardInputMixin extends net.minecraft.client.player.ClientInput {
*///?} else
abstract class KeyboardInputMixin extends net.minecraft.client.player.Input {
    @Inject(method = "tick", at = @At("TAIL"))
    private void cuelib$still(CallbackInfo ci) {
        if (!CueCamera.active()) return;
        //? if >=1.21.5 {
        /*keyPresses = net.minecraft.world.entity.player.Input.EMPTY;
        moveVector = net.minecraft.world.phys.Vec2.ZERO;
        *///?} else if >=1.21.2 {
        /*keyPresses = net.minecraft.world.entity.player.Input.EMPTY;
        forwardImpulse = leftImpulse = 0;
        *///?} else {
        forwardImpulse = leftImpulse = 0;
        up = down = left = right = jumping = shiftKeyDown = false;
        //?}
    }
}
