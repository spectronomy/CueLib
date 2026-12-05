package dev.spectronomy.cuelib.mixin;

import dev.spectronomy.cuelib.api.Act;
import dev.spectronomy.cuelib.client.SceneView;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** acts, after vanilla has posed everything else (sitting included) */
@Mixin(PlayerModel.class)
abstract class PlayerModelMixin {
    //? if >=1.21.2 {
    /*@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/PlayerRenderState;)V", at = @At("TAIL"))
    private void cuelib$act(net.minecraft.client.renderer.entity.state.PlayerRenderState s, CallbackInfo ci) {
        Act a = SceneView.act(s.id);
        float age = s.ageInTicks;
        PlayerModel self = (PlayerModel) (Object) this;
    *///?} else {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void cuelib$act(LivingEntity e, float limbSwing, float limbSwingAmount, float age, float headYaw, float headPitch, CallbackInfo ci) {
        Act a = SceneView.act(e.getId());
        PlayerModel<?> self = (PlayerModel<?>) (Object) this;
    //?}
        if (a == null) return;
        if (a.kind() == Act.Kind.LIE) {
            // flat out: no sitting bend in the legs, arms along the body
            for (ModelPart limb : new ModelPart[]{self.rightLeg, self.leftLeg, self.rightArm, self.leftArm}) limb.setRotation(0, 0, 0);
            //? if <1.21.2 {
            self.rightPants.copyFrom(self.rightLeg); // later the sleeves and pants are children of the limbs and just follow
            self.leftPants.copyFrom(self.leftLeg);
            self.rightSleeve.copyFrom(self.rightArm);
            self.leftSleeve.copyFrom(self.leftArm);
            //?}
        } else if (a.kind() == Act.Kind.WAVE) {
            // the right arm up and swinging
            ModelPart arm = self.rightArm;
            arm.xRot = -2.8f;
            arm.yRot = 0;
            arm.zRot = 0.35f + Mth.sin(age * 0.5f) * 0.35f; // positive is outwards for the right arm
            //? if <1.21.2
            self.rightSleeve.copyFrom(arm);
        }
    }
}
