package dev.spectronomy.cuelib.mixin;

import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** a mannequin rides its seat only on the clients, the server never hears of it */
@Mixin(ClientboundSetPassengersPacket.class)
public interface PassengersPacketAccess {
    @Mutable
    @Accessor("passengers")
    void cuelib$setPassengers(int[] passengers);
}
