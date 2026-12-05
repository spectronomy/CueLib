package dev.spectronomy.cuelib.mixin;

import dev.spectronomy.cuelib.client.FilmMusic;
import net.minecraft.client.sounds.MusicManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** the game's music doesn't start over a scene's own */
@Mixin(MusicManager.class)
abstract class MusicManagerMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void cuelib$quiet(CallbackInfo ci) {
        if (FilmMusic.playing()) ci.cancel();
    }
}
