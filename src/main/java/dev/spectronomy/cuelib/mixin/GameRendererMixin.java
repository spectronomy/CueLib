package dev.spectronomy.cuelib.mixin;

import dev.spectronomy.cuelib.api.client.CueCamera;
import net.minecraft.client.Camera;
//? if >=1.21
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** the shot's field of view, our overlay (bars, chat, black) between the hud and any screen, and on 1.20 the roll */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
    //? if <26.1 {
    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    //? if >=1.21.2 {
    /*private void cuelib$fov(Camera camera, float partialTick, boolean useFovSetting, CallbackInfoReturnable<Float> cir) {
        if (useFovSetting) cir.setReturnValue(CueCamera.fov(cir.getReturnValue(), partialTick));
    *///?} else {
    private void cuelib$fov(Camera camera, float partialTick, boolean useFovSetting, CallbackInfoReturnable<Double> cir) {
        if (useFovSetting) cir.setReturnValue((double) CueCamera.fov(cir.getReturnValue().floatValue(), partialTick));
    //?}
    }
    //?}

    // 26.2 draws the gui from Gui, so GuiMixin puts the overlay in there
    //? if <26.2 {
    // 26.1 moved the gui out of render into extractGui, the rest is the same
    @Inject(method = {"render", "extractGui"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;getOverlay()Lnet/minecraft/client/gui/screens/Overlay;", ordinal = 0))
    //? if >=26.1 {
    /*private void cuelib$overlay(DeltaTracker delta, boolean renderLevel, boolean resourcesLoaded, CallbackInfo ci, @com.llamalad7.mixinextras.sugar.Local GuiGraphics g) {
        if (Minecraft.getInstance().level != null) CueCamera.overlay(g, delta.getGameTimeDeltaPartialTick(false));
    }
    *///?} else if >=1.21.6 {
    /*private void cuelib$overlay(DeltaTracker delta, boolean renderLevel, CallbackInfo ci, @com.llamalad7.mixinextras.sugar.Local GuiGraphics g) {
        // the gui is collected first and drawn at the end, so this just goes in after the hud
        if (Minecraft.getInstance().level != null) CueCamera.overlay(g, delta.getGameTimeDeltaPartialTick(false));
    }
    *///?} else {
    //? if >=1.21 {
    private void cuelib$overlay(DeltaTracker delta, boolean renderLevel, CallbackInfo ci) {
        float partialTick = delta.getGameTimeDeltaPartialTick(false);
    //?} else
    /*private void cuelib$overlay(float partialTick, long nanos, boolean renderLevel, CallbackInfo ci) {*/
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
        CueCamera.overlay(g, partialTick);
        g.flush();
    }
    //?}
    //?}

    //? if <1.21 {
    /*// 1.20 turns the view by pitch and yaw only, so the shot's roll goes in first (where forge puts its own camera roll)
    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setup(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/world/entity/Entity;ZZF)V", shift = At.Shift.AFTER))
    private void cuelib$roll(float partialTick, long nanos, com.mojang.blaze3d.vertex.PoseStack ps, CallbackInfo ci) {
        float roll = CueCamera.roll();
        if (roll != 0) ps.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(roll));
    }
    *///?}
}
