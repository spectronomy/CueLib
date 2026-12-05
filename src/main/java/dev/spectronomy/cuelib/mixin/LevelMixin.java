package dev.spectronomy.cuelib.mixin;

import dev.spectronomy.cuelib.client.SceneView;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** how hard it rains in the scene, on the client's level only (the sky, the light, the rain itself all ask this) */
@Mixin(Level.class)
abstract class LevelMixin {
    @Inject(method = "getRainLevel", at = @At("HEAD"), cancellable = true)
    private void cuelib$sceneRain(float delta, CallbackInfoReturnable<Float> cir) {
        if ((Object) this instanceof ClientLevel && SceneView.weather() != null) cir.setReturnValue(SceneView.rain());
    }

    @Inject(method = "getThunderLevel", at = @At("HEAD"), cancellable = true)
    private void cuelib$sceneThunder(float delta, CallbackInfoReturnable<Float> cir) {
        if ((Object) this instanceof ClientLevel && SceneView.weather() != null) cir.setReturnValue(SceneView.thunder() * SceneView.rain());
    }

    //? if >=1.21.11 && <26.1 {
    /*// the sky follows the day timeline, which reads this (DimensionTypeMixin before 1.21.11, ClientClockManagerMixin from 26.1). only on the render
    // thread, the integrated server keeps the real time
    @Inject(method = "getDayTime", at = @At("HEAD"), cancellable = true)
    private void cuelib$sceneTime(CallbackInfoReturnable<Long> cir) {
        if (!((Object) this instanceof ClientLevel level) || !com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) return;
        long t = SceneView.time();
        if (t < 0 && level.dimension() == dev.spectronomy.cuelib.api.Cue.STAGE) t = 6000; // the stage stays at noon, like its old fixed_time
        if (t >= 0) cir.setReturnValue(t);
    }
    *///?}
}
