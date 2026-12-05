package dev.spectronomy.cuelib;

import net.minecraft.resources.ResourceLocation;

/** the mod itself. the api is in dev.spectronomy.cuelib.api (server) and api.client (camera). */
//? if fabric {
/*public final class CueLib implements net.fabricmc.api.ModInitializer {
    @Override public void onInitialize() { Network.register(); }
*///?} else if forge {
/*@net.minecraftforge.fml.common.Mod(CueLib.ID)
public final class CueLib {
    public CueLib() { Network.register(); }
*///?} else {
@net.neoforged.fml.common.Mod(CueLib.ID)
public final class CueLib {
    public CueLib() { Network.register(); }
//?}

    public static final String ID = "cuelib";

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ID, path);
    }
}
