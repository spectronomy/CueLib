package dev.spectronomy.cuelib.mixin;

import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/** the packet only takes real ServerPlayers, a mannequin needs its entry put in by hand */
@Mixin(ClientboundPlayerInfoUpdatePacket.class)
public interface PlayerInfoPacketAccess {
    @Mutable
    @Accessor("entries")
    void cuelib$setEntries(List<ClientboundPlayerInfoUpdatePacket.Entry> entries);
}
