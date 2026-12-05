package dev.spectronomy.cuelib;

/** the few things each loader does its own way. everything else in cuelib is plain minecraft through mixins. */
public final class Platform {
    public static boolean isClient() {
        //? if fabric {
        /*return net.fabricmc.loader.api.FabricLoader.getInstance().getEnvironmentType() == net.fabricmc.api.EnvType.CLIENT;
        *///?} else if forge {
        /*return net.minecraftforge.fml.loading.FMLEnvironment.dist.isClient();
        *///?} else if >=1.21.11 {
        /*return net.neoforged.fml.loading.FMLEnvironment.getDist().isClient();
        *///?} else {
        return net.neoforged.fml.loading.FMLEnvironment.dist.isClient();
        //?}
    }

    private Platform() {}
}
