package dev.spectronomy.cuelib.mixin;

import dev.spectronomy.cuelib.scene.Scenes;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * a player in a scene is out of reach of every block and entity, as far as the server is concerned. the server checks
 * this before breaking, placing, opening, hitting or interacting, and sends the real blocks back, so nothing desyncs
 */
//? if >=1.21 {
@Mixin(Player.class)
abstract class PlayerReachMixin {
    @Inject(method = "canInteractWithBlock", at = @At("HEAD"), cancellable = true)
    private void cuelib$noBlocks(BlockPos pos, double extra, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof ServerPlayer p && Scenes.handsOff(p)) cir.setReturnValue(false);
    }

    @Inject(method = "canInteractWithEntity(Lnet/minecraft/world/phys/AABB;D)Z", at = @At("HEAD"), cancellable = true)
    private void cuelib$noEntities(AABB box, double extra, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof ServerPlayer p && Scenes.handsOff(p)) cir.setReturnValue(false);
    }
}
//?} else {
/*// 1.20 measures the reach in each packet handler, there's nothing shared to hook. so entities are refused right here,
// once the packet is on the server thread (blocks: ServerPlayerGameModeMixin)
@Mixin(net.minecraft.server.network.ServerGamePacketListenerImpl.class)
abstract class PlayerReachMixin {
    @org.spongepowered.asm.mixin.Shadow public ServerPlayer player;

    @Inject(method = "handleInteract", at = @At(value = "INVOKE", shift = At.Shift.AFTER, target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V"), cancellable = true)
    private void cuelib$noEntities(net.minecraft.network.protocol.game.ServerboundInteractPacket packet, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (Scenes.handsOff(player)) ci.cancel();
    }
}
*///?}
