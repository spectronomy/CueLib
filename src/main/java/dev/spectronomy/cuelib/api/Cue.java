package dev.spectronomy.cuelib.api;

import dev.spectronomy.cuelib.CueLib;
import dev.spectronomy.cuelib.scene.Cutscene;
import dev.spectronomy.cuelib.scene.SceneLoader;
import dev.spectronomy.cuelib.scene.Scenes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;

/**
 * the server side of cuelib, start here.
 *
 * <pre>{@code
 * CueScene s = Cue.open(server, ResourceLocation.fromNamespaceAndPath("mymod", "campfire"));
 * s.join(player);                       // sits them at the first free seat
 * s.camera("main", Transition.fade(30));
 * ...
 * s.close();                            // everyone goes back to where they were
 * }</pre>
 */
public final class Cue {
    /** an empty void dimension where scenes get built, far apart from each other */
    public static final ResourceKey<Level> STAGE = ResourceKey.create(Registries.DIMENSION, CueLib.id("stage"));

    /**
     * reads a scene from the structure with this id: data/&lt;namespace&gt;/structure/&lt;path&gt;.nbt (structures/ on 1.20.1) in a mod or
     * datapack, or one saved in this world with a structure block or /cuelib export
     */
    public static SceneDef load(MinecraftServer server, ResourceLocation id) throws CueException {
        return SceneLoader.load(server, id).def();
    }

    /**
     * opens the scene on the stage, building it there the first time (and again whenever the structure changes).
     * if it's open already you get that one.
     */
    public static CueScene open(MinecraftServer server, ResourceLocation id) throws CueException {
        return Scenes.open(server, id);
    }

    /** opens a scene on a place that's already in the world (nothing gets built). origin is the def's zero point */
    public static CueScene openAt(ServerLevel level, BlockPos origin, SceneDef def) throws CueException {
        return Scenes.openAt(level, origin, def);
    }

    /**
     * plays a cutscene file (data/&lt;namespace&gt;/cuelib/cutscene/&lt;path&gt;.json): opens its scene, puts the players
     * in it and runs the steps. with "end": "close" (the default) everyone is back where they were once it's over.
     * players already in that scene stay at their places
     */
    public static CueScene play(MinecraftServer server, ResourceLocation cutscene, Collection<ServerPlayer> players) throws CueException {
        ResourceLocation scene = Cutscene.load(server, cutscene, null).scene();
        if (scene == null) throw new CueException("cutscene " + cutscene + " has no \"scene\", so it can only run in a scene that's open (CueScene.play)");
        CueScene s = open(server, scene);
        for (ServerPlayer p : players) s.join(p);
        s.play(cutscene);
        return s;
    }

    /**
     * reads the scene's structure again, for an edited file or a fresh /cuelib export. if it's open it gets rebuilt
     * and everyone moves over at the same places; returns that new scene, or null when it wasn't open
     */
    public static @Nullable CueScene reload(MinecraftServer server, ResourceLocation id) throws CueException {
        return Scenes.reload(server, id);
    }

    public static @Nullable CueScene find(ResourceLocation id) { return Scenes.find(id); }

    public static @Nullable CueScene sceneOf(ServerPlayer player) { return Scenes.of(player); }

    public static Collection<? extends CueScene> all() { return Scenes.all(); }

    private Cue() {}
}
