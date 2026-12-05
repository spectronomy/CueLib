package dev.spectronomy.cuelib.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.spectronomy.cuelib.client.SceneView;
import net.minecraft.util.Mth;
import net.minecraft.world.level.dimension.DimensionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** the scene's time of day for the sky and the light. only on the render thread, the integrated server keeps the real one */
@Mixin(DimensionType.class)
abstract class DimensionTypeMixin {
    @Inject(method = "timeOfDay", at = @At("HEAD"), cancellable = true)
    private void cuelib$sceneTime(long dayTime, CallbackInfoReturnable<Float> cir) {
        long t = SceneView.time();
        if (t < 0 || !RenderSystem.isOnRenderThread()) return;
        // vanilla's own curve, just with our time (the stage's fixed_time would win otherwise)
        double d0 = Mth.frac(t / 24000.0 - 0.25);
        double d1 = 0.5 - Math.cos(d0 * Math.PI) / 2.0;
        cir.setReturnValue((float) (d0 * 2.0 + d1) / 3.0F);
    }
}
