package dev.spectronomy.cuelib.mixin;

//? if >=26.1 {
/*import dev.spectronomy.cuelib.api.Cue;
import dev.spectronomy.cuelib.client.SceneView;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// the scene's time of day from 26.1, where the sky reads the world clock (LevelMixin.getDayTime before that).
// only in the stage, which runs on the overworld clock and stays at noon when the scene doesn't say
//? if >=26.3 {
/^@Mixin(net.minecraft.client.ClientClockManager.ClientClockInstance.class)
abstract class ClientClockManagerMixin {
    // 26.3 asks each clock's own instance, which doesn't know which clock it is: in the stage they all read the scene's time
    @Inject(method = "totalTicks", at = @At("HEAD"), cancellable = true)
    private void cuelib$sceneTime(CallbackInfoReturnable<Long> cir) {
^///?} else {
@Mixin(net.minecraft.client.ClientClockManager.class)
abstract class ClientClockManagerMixin {
    @Inject(method = "getTotalTicks", at = @At("HEAD"), cancellable = true)
    private void cuelib$sceneTime(net.minecraft.core.Holder<net.minecraft.world.clock.WorldClock> clock, CallbackInfoReturnable<Long> cir) {
        if (!clock.is(net.minecraft.world.clock.WorldClocks.OVERWORLD)) return;
//?}
        var level = Minecraft.getInstance().level;
        if (level == null || level.dimension() != Cue.STAGE) return;
        long t = SceneView.time();
        cir.setReturnValue(t >= 0 ? t : 6000);
    }
}
*///?}
