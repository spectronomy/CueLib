package dev.spectronomy.cuelib.mixin;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Entity.class)
public interface EntityAccess {
    /** the id as it is, even before it's assigned (getId throws then from 26.2, and a fresh player asks for its held item that early) */
    @Accessor("id")
    int cuelib$id();
}
