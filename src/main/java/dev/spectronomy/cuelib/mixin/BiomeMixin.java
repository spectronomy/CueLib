package dev.spectronomy.cuelib.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.spectronomy.cuelib.client.SceneView;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** the stage is all the_void, which never rains. the renderer asks the biome, so the biome says what the scene wants */
@Mixin(Biome.class)
abstract class BiomeMixin {
    @Inject(method = "hasPrecipitation", at = @At("HEAD"), cancellable = true)
    private void cuelib$scenePrecipitation(CallbackInfoReturnable<Boolean> cir) {
        if (SceneView.weather() != null && RenderSystem.isOnRenderThread()) cir.setReturnValue(SceneView.precipitation() != Biome.Precipitation.NONE);
    }

    @Inject(method = "getPrecipitationAt", at = @At("HEAD"), cancellable = true)
    private void cuelib$sceneKind(CallbackInfoReturnable<Biome.Precipitation> cir) {
        if (SceneView.weather() != null && RenderSystem.isOnRenderThread()) cir.setReturnValue(SceneView.precipitation());
    }
}
