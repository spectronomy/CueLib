package dev.spectronomy.cuelib.mixin;

import dev.spectronomy.cuelib.api.CamPose;
import dev.spectronomy.cuelib.api.client.CueCamera;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** the cue camera goes wherever the shot says, right after vanilla has put it at the player's eyes */
@Mixin(value = Camera.class, priority = 1500) // after camera mods (third person, roll...), so the shot has the last word
abstract class CameraMixin {
    @Shadow private boolean detached;
    @Shadow protected abstract void setPosition(Vec3 pos);
    //? if neoforge {
    @Shadow protected abstract void setRotation(float yRot, float xRot, float roll);
    //?} else
    /*@Shadow protected abstract void setRotation(float yRot, float xRot);*/
    //? if !neoforge && >=1.21 {
    /*@Shadow @org.spongepowered.asm.mixin.Final private org.joml.Quaternionf rotation;
    @Shadow @org.spongepowered.asm.mixin.Final private org.joml.Vector3f forwards, up, left;
    //? if >=26.2 {
    /^@Shadow @org.spongepowered.asm.mixin.Final private static org.joml.Vector3fc FORWARDS, UP, LEFT;
    ^///?} else
    @Shadow @org.spongepowered.asm.mixin.Final private static org.joml.Vector3f FORWARDS, UP, LEFT;
    *///?}
    @Shadow public abstract Vec3 getPosition();
    @Shadow public abstract float getYRot();
    @Shadow public abstract float getXRot();

    //? if >=26.1 {
    /*// the field of view lives in the camera now (GameRendererMixin before 26.1)
    @Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
    private void cuelib$fov(float partialTick, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(CueCamera.fov(cir.getReturnValue(), partialTick));
    }

    @Inject(method = "alignWithEntity", at = @At("TAIL"))
    private void cuelib$shot(float partialTick, CallbackInfo ci) {
    *///?} else if >=1.21.11 {
    /*@Inject(method = "setup", at = @At("TAIL"))
    private void cuelib$shot(net.minecraft.world.level.Level level, Entity entity, boolean detached, boolean mirrored, float partialTick, CallbackInfo ci) {
    *///?} else {
    @Inject(method = "setup", at = @At("TAIL"))
    private void cuelib$shot(BlockGetter level, Entity entity, boolean detached, boolean mirrored, float partialTick, CallbackInfo ci) {
    //?}
        CamPose p = CueCamera.frame(CamPose.of(getPosition(), getYRot(), getXRot()), partialTick);
        if (p == null) return;
        setPosition(p.pos());
        //? if neoforge {
        setRotation(p.yaw(), p.pitch(), p.roll());
        //?} else if >=1.21 {
        /*setRotation(p.yaw(), p.pitch());
        // vanilla's camera has no roll: the same rotation neoforge's camera builds, and the view follows it
        float d = (float) (Math.PI / 180);
        rotation.rotationYXZ((float) Math.PI - p.yaw() * d, -p.pitch() * d, -p.roll() * d);
        FORWARDS.rotate(rotation, forwards);
        UP.rotate(rotation, up);
        LEFT.rotate(rotation, left);
        *///?} else {
        /*setRotation(p.yaw(), p.pitch()); // the roll: GameRendererMixin, 1.20 builds the view from these two
        *///?}
        this.detached = CueCamera.showSelf(); // a detached camera draws the player's own body
    }
}
