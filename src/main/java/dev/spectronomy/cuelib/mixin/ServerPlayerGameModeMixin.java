package dev.spectronomy.cuelib.mixin;

import dev.spectronomy.cuelib.scene.Scenes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** right-clicking the air does nothing in a scene either: no pearls, buckets or fire charges thrown into the set */
@Mixin(ServerPlayerGameMode.class)
abstract class ServerPlayerGameModeMixin {
    @Inject(method = "useItem", at = @At("HEAD"), cancellable = true)
    private void cuelib$noItems(ServerPlayer p, Level level, ItemStack stack, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        if (Scenes.handsOff(p)) {
            p.inventoryMenu.sendAllDataToRemote(); // whatever the client thought it used up comes back
            cir.setReturnValue(InteractionResult.PASS);
        }
    }

    //? if <1.21 {
    /*// 1.20 has no reach check to hook (PlayerReachMixin), so blocks are refused here. vanilla then sends the real ones
    // back and acks the client's guess, like it does for a block out of reach
    @org.spongepowered.asm.mixin.Shadow protected net.minecraft.server.level.ServerLevel level;
    @org.spongepowered.asm.mixin.Shadow @org.spongepowered.asm.mixin.Final protected ServerPlayer player;

    @Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true)
    private void cuelib$noBlocks(ServerPlayer p, Level level, ItemStack stack, InteractionHand hand, net.minecraft.world.phys.BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        cuelib$noItems(p, level, stack, hand, cir);
    }

    @Inject(method = "handleBlockBreakAction", at = @At("HEAD"), cancellable = true)
    private void cuelib$noBreaking(net.minecraft.core.BlockPos pos, net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action action,
                                   net.minecraft.core.Direction face, int maxY, int sequence, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (!Scenes.handsOff(player)) return;
        player.connection.send(new net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket(pos, level.getBlockState(pos)));
        ci.cancel();
    }
    *///?}
}
