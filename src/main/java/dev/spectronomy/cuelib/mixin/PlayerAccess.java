package dev.spectronomy.cuelib.mixin;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

//? if >=1.21.9 {
/*@Mixin(net.minecraft.world.entity.Avatar.class)
*///?} else
@Mixin(Player.class)
public interface PlayerAccess {
    /** which skin layers show (hat, jacket, sleeves...). a fresh player has them all off */
    @Accessor("DATA_PLAYER_MODE_CUSTOMISATION")
    static EntityDataAccessor<Byte> cuelib$skinParts() { throw new AssertionError(); }
}
