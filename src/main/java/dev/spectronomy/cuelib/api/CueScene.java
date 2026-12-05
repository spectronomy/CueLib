package dev.spectronomy.cuelib.api;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * an open scene on the server. players in it sit or stand at its places, everyone's camera shows the same shot, and
 * they can't move, get hurt or break anything until they leave. all of it runs on the server thread.
 */
public interface CueScene {
    ResourceLocation id();

    SceneDef def();

    ServerLevel level();

    /** the scene's lowest corner in the world; the def's positions are relative to it */
    BlockPos origin();

    /** false once it's closing: nobody new gets in */
    boolean isOpen();

    /** puts the player at the first free place (in name order). false when all are taken or the scene is closing */
    boolean join(ServerPlayer player);

    /** puts the player at this place, or moves them there if they're already in. false when it's taken or doesn't exist */
    boolean join(ServerPlayer player, String place);

    /** fades the player out and brings them back to wherever they were before they joined */
    void leave(ServerPlayer player);

    /** everyone leaves; the scene is gone once the last one is back (CueEvents.onClosed) */
    void close();

    /** everyone's camera goes to this named camera (except players who got their own shot) */
    void camera(String name, Transition transition);

    /** any shot, like a slow move between two of the scene's cameras (see cameraPose) */
    void show(Shot shot, Transition transition);

    /** the current shared shot, which late joiners get too */
    Shot shot();

    /** just this player's camera goes to this named camera, the others keep theirs */
    void camera(ServerPlayer player, String name, Transition transition);

    /** a shot for this player alone, like a close-up of their own seat. it stays theirs until showShared */
    void show(ServerPlayer player, Shot shot, Transition transition);

    /** back to the shot everyone else sees */
    void showShared(ServerPlayer player, Transition transition);

    /** the shot this player sees right now: their own, or the shared one */
    Shot shot(ServerPlayer player);

    void look(CueLook look);

    CueLook look();

    /** fades everyone's picture to black (1) or back (0). the shot keeps going underneath */
    void fade(float black, int ticks);

    /** what this player does, over whatever their place does. Act.NONE: just sit or stand; null: what the place does */
    void act(ServerPlayer player, @Nullable Act act);

    /** what whoever is at this place does (a player or the mannequin). throws if there's no such place */
    void act(String place, Act act);

    /**
     * a stand-in with this player's skin at the place while nobody's there (a lobby with empty chairs looks dead).
     * skin is a player name; null takes the mannequin away. throws if there's no such place
     */
    void mannequin(String place, @Nullable String skin);

    /** the time of day players in this scene see, 0..24000 like /time; -1 for the world's own */
    void time(long time);

    long time();

    /** the weather players in this scene see; null for the world's own. nothing really gets wet */
    void weather(@Nullable Weather weather);

    @Nullable Weather weather();

    /**
     * music for everyone in the scene instead of the game's, faded in and out, on their music slider. any sound id
     * works (minecraft:music_disc.otherside, a sound of your mod). null gives them the game's music back. players who
     * join later hear it too, players who leave stop hearing it
     */
    void music(@Nullable ResourceLocation sound, float volume);

    default void music(@Nullable ResourceLocation sound) { music(sound, 1); }

    @Nullable ResourceLocation music();

    /**
     * runs a cutscene from data/&lt;namespace&gt;/cuelib/cutscene/&lt;path&gt;.json in this scene, with whoever is in
     * it (the file's own "scene" is ignored here). replaces one that's running. throws when the file is missing or broken
     */
    void play(ResourceLocation cutscene) throws CueException;

    /** the cutscene running right now, or null */
    @Nullable ResourceLocation cutscene();

    /** a camera of this scene in world coordinates, for building your own shots. throws if there's no such camera */
    CamPose cameraPose(String name);

    /** a place of this scene in world coordinates: where the seat is, or the feet of whoever stands there */
    Vec3 placePos(String name);

    List<ServerPlayer> players();

    @Nullable String placeOf(ServerPlayer player);

    List<String> freePlaces();
}
