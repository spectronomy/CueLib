package dev.spectronomy.cuelib.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.spectronomy.cuelib.api.Act;
import dev.spectronomy.cuelib.client.SceneView;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** lying down: on their back, the head pointing away from where the place faces, centred on the place. on 1.20 also the body of anyone on a seat */
@Mixin(PlayerRenderer.class)
abstract class PlayerRendererMixin {
    //? if >=1.21.2 {
    /*@Inject(method = "setupRotations(Lnet/minecraft/client/renderer/entity/state/PlayerRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;FF)V", at = @At("TAIL"))
    private void cuelib$lie(net.minecraft.client.renderer.entity.state.PlayerRenderState s, PoseStack pose, float yBodyRot, float scale, CallbackInfo ci) {
        net.minecraft.world.entity.Entity p = net.minecraft.client.Minecraft.getInstance().level.getEntity(s.id); // the state is a copy, the seat is on the real one
        if (p == null) return;
    *///?} else if >=1.21 {
    @Inject(method = "setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V", at = @At("TAIL"))
    private void cuelib$lie(AbstractClientPlayer p, PoseStack pose, float bob, float yBodyRot, float partialTick, float scale, CallbackInfo ci) {
    //?} else {
    /*@Inject(method = "setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFF)V", at = @At("TAIL"))
    private void cuelib$lie(AbstractClientPlayer p, PoseStack pose, float bob, float yBodyRot, float partialTick, CallbackInfo ci) {
    *///?}
        Act a = SceneView.act(p.getId());
        if (a == null || a.kind() != Act.Kind.LIE) return;
        // on a seat the feet hang below it, the back should rest on the seat itself
        if (p.getVehicle() != null) pose.translate(0, p.getVehicle().getY() - p.getY(), 0);
        pose.mulPose(Axis.XP.rotationDegrees(-90)); // face up
        pose.translate(0, -0.9f, 0.13f); // half a body back, and the back just off the ground
    }

    //? if <1.21 {
    /*// 1.20 spawns a player with the body at 0 and only drags it to within 50° of where they look, so anyone on a seat
    // (mannequins too) sat twisted. later versions take the body from the spawn packet. here it faces the seat
    @Inject(method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("HEAD"))
    private void cuelib$seated(AbstractClientPlayer p, float yaw, float partialTick, PoseStack pose, net.minecraft.client.renderer.MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (!(p.getVehicle() instanceof net.minecraft.world.entity.Display seat)) return;
        float head = net.minecraft.util.Mth.clamp(net.minecraft.util.Mth.wrapDegrees(p.yHeadRot - seat.getYRot()), -85, 85); // no owl heads
        p.yBodyRot = p.yBodyRotO = p.yHeadRot - head;
    }
    *///?}
}
