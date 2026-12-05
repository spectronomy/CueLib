package dev.spectronomy.cuelib.mixin;

import dev.spectronomy.cuelib.DevServerTest;
import dev.spectronomy.cuelib.scene.Scenes;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.BooleanSupplier;

/** scenes tick with the server, and give their seats back before the world gets saved for the last time */
@Mixin(MinecraftServer.class)
abstract class MinecraftServerMixin {
    @Inject(method = "tickServer", at = @At("TAIL"))
    private void cuelib$tick(BooleanSupplier hasTime, CallbackInfo ci) {
        Scenes.onTick((MinecraftServer) (Object) this);
        DevServerTest.tick((MinecraftServer) (Object) this);
    }

    @Inject(method = "stopServer", at = @At("HEAD"))
    private void cuelib$stop(CallbackInfo ci) { Scenes.onStop(); }
}
