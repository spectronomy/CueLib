package dev.spectronomy.cuelib.api;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.ApiStatus;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * what happens to scenes, on the server thread. plain listeners, the same on every loader. register them once,
 * from your mod's setup.
 */
public final class CueEvents {
    private static final List<Consumer<CueScene>> OPENED = new CopyOnWriteArrayList<>(), CLOSED = new CopyOnWriteArrayList<>();
    private static final List<BiConsumer<CueScene, ServerPlayer>> JOINED = new CopyOnWriteArrayList<>(), LEFT = new CopyOnWriteArrayList<>();
    private static final List<BiConsumer<CueScene, ResourceLocation>> CUTSCENE_ENDED = new CopyOnWriteArrayList<>();

    /** a scene was opened */
    public static void onOpened(Consumer<CueScene> listener) { OPENED.add(listener); }

    /** a scene is gone: closed and everyone is back where they were (or logged out) */
    public static void onClosed(Consumer<CueScene> listener) { CLOSED.add(listener); }

    /** a player got into a scene */
    public static void onJoined(BiConsumer<CueScene, ServerPlayer> listener) { JOINED.add(listener); }

    /** a player is out of a scene: back where they were, logged out, or taken away by something else */
    public static void onLeft(BiConsumer<CueScene, ServerPlayer> listener) { LEFT.add(listener); }

    /** a cutscene is over: it ran to the end, got skipped, got replaced by another, or its scene closed */
    public static void onCutsceneEnded(BiConsumer<CueScene, ResourceLocation> listener) { CUTSCENE_ENDED.add(listener); }

    @ApiStatus.Internal public static void opened(CueScene s) { OPENED.forEach(l -> l.accept(s)); }

    @ApiStatus.Internal public static void closed(CueScene s) { CLOSED.forEach(l -> l.accept(s)); }

    @ApiStatus.Internal public static void joined(CueScene s, ServerPlayer p) { JOINED.forEach(l -> l.accept(s, p)); }

    @ApiStatus.Internal public static void left(CueScene s, ServerPlayer p) { LEFT.forEach(l -> l.accept(s, p)); }

    @ApiStatus.Internal public static void cutsceneEnded(CueScene s, ResourceLocation id) { CUTSCENE_ENDED.forEach(l -> l.accept(s, id)); }

    private CueEvents() {}
}
