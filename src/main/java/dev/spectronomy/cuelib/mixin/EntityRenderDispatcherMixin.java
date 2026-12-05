package dev.spectronomy.cuelib.mixin;

import dev.spectronomy.cuelib.api.client.CueCamera;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * nothing the lens sits inside gets drawn while the cue camera is on. a camera marker's lens is right in its armor
 * stand's head, and /cuelib preview would show nothing but the inside of that stick
 */
@Mixin(EntityRenderDispatcher.class)
abstract class EntityRenderDispatcherMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    //? if >=26.3 {
    /*private void cuelib$notOnTheLens(Entity e, Frustum frustum, double camX, double camY, double camZ, float partialTick, CallbackInfoReturnable<Boolean> cir) {
    *///?} else
    private void cuelib$notOnTheLens(Entity e, Frustum frustum, double camX, double camY, double camZ, CallbackInfoReturnable<Boolean> cir) {
        if (CueCamera.active() && e.getBoundingBox().inflate(0.2).contains(camX, camY, camZ)) cir.setReturnValue(false);
    }
}
