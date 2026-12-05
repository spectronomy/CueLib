package dev.spectronomy.cuelib.mixin;

import dev.spectronomy.cuelib.api.client.CueCamera;
//? if >=1.21
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * no hud while the cue camera is on (the chat comes back through CueCamera.overlay, if the look wants it), and a
 * soft fade back in after it. other mods' hud layers are drawn from Gui.render too, so they go and come back with it
 */
//? if forge {
/*@Mixin({Gui.class, net.minecraftforge.client.gui.overlay.ForgeGui.class}) // forge's hud has its own render
*///?} else
@Mixin(Gui.class)
abstract class GuiMixin {
    //? if >=26.2 {
    /*// 26.2 split the hud out into Hud, which Gui draws before overlays and screens: the hud goes or stays, then our
    // overlay goes right after it (GameRendererMixin did that part before)
    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "extractRenderState(Lnet/minecraft/client/DeltaTracker;ZZ)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Hud;extractRenderState(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V"))
    private void cuelib$hud(net.minecraft.client.gui.Hud hud, GuiGraphics g, DeltaTracker delta, com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original) {
        float partialTick = delta.getGameTimeDeltaPartialTick(false);
        if (CueCamera.hudAlpha(partialTick) >= 0.5f) original.call(hud, g, delta);
        if (net.minecraft.client.Minecraft.getInstance().level != null) CueCamera.overlay(g, partialTick);
    }
    *///?} else {
    //? if >=1.21 {
    @Inject(method = {"render", "extractRenderState"}, at = @At("HEAD"), cancellable = true) // extractRenderState from 26.1
    private void cuelib$hud(GuiGraphics g, DeltaTracker delta, CallbackInfo ci) {
        float a = CueCamera.hudAlpha(delta.getGameTimeDeltaPartialTick(false));
    //?} else {
    /*@Inject(method = "render", at = @At("HEAD"), cancellable = true) // forge's two targets need every name to exist
    private void cuelib$hud(GuiGraphics g, float partialTick, CallbackInfo ci) {
        float a = CueCamera.hudAlpha(partialTick);
    *///?}
        //? if >=1.21.2 {
        /*if (a < 0.5f) ci.cancel(); // there's no tint for the whole gui any more, so it comes back halfway through the fade
        *///?} else {
        if (a <= 0.001f) ci.cancel();
        else if (a < 1) g.setColor(1, 1, 1, a);
        //?}
    }
    //?}

    //? if <1.21.2 {
    @Inject(method = "render", at = @At("TAIL"))
    //? if >=1.21 {
    private void cuelib$hudDone(GuiGraphics g, DeltaTracker delta, CallbackInfo ci) {
        float partialTick = delta.getGameTimeDeltaPartialTick(false);
    //?} else
    /*private void cuelib$hudDone(GuiGraphics g, float partialTick, CallbackInfo ci) {*/
        if (CueCamera.hudAlpha(partialTick) < 1) g.setColor(1, 1, 1, 1); // only undo our own tint
    }
    //?}
}
