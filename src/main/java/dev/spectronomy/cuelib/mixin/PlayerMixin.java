package dev.spectronomy.cuelib.mixin;

import dev.spectronomy.cuelib.client.SceneView;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** the item someone holds for the scene (Act.held). client side only, nobody's inventory changes */
//? if >=1.21.5 {
/*@Mixin(net.minecraft.world.entity.LivingEntity.class) // 1.21.5 moved the equipment down to every living entity
*///?} else
@Mixin(Player.class)
abstract class PlayerMixin {
    @Inject(method = "getItemBySlot", at = @At("HEAD"), cancellable = true)
    private void cuelib$heldForShow(EquipmentSlot slot, CallbackInfoReturnable<ItemStack> cir) {
        if (slot != EquipmentSlot.MAINHAND || !((Object) this instanceof AbstractClientPlayer p)) return;
        ItemStack s = SceneView.held(((EntityAccess) p).cuelib$id());
        if (s != null) cir.setReturnValue(s);
    }
}
