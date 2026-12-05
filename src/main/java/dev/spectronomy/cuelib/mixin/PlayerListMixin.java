package dev.spectronomy.cuelib.mixin;

import dev.spectronomy.cuelib.scene.Scenes;
import net.minecraft.network.Connection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** players coming and going */
@Mixin(PlayerList.class)
abstract class PlayerListMixin {
    @Inject(method = "placeNewPlayer", at = @At("TAIL"))
    //? if >=1.21 {
    private void cuelib$login(Connection c, ServerPlayer p, net.minecraft.server.network.CommonListenerCookie cookie, CallbackInfo ci) { Scenes.onLogin(p); }
    //?} else
    /*private void cuelib$login(Connection c, ServerPlayer p, CallbackInfo ci) { Scenes.onLogin(p); }*/

    @Inject(method = "remove", at = @At("HEAD"))
    private void cuelib$logout(ServerPlayer p, CallbackInfo ci) { Scenes.onLogout(p); }
}
