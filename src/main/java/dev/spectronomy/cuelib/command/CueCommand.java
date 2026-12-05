package dev.spectronomy.cuelib.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.spectronomy.cuelib.Network;
import dev.spectronomy.cuelib.api.Act;
import dev.spectronomy.cuelib.api.CamPose;
import dev.spectronomy.cuelib.api.Cue;
import dev.spectronomy.cuelib.api.CueException;
import dev.spectronomy.cuelib.api.CueLook;
import dev.spectronomy.cuelib.api.CueScene;
import dev.spectronomy.cuelib.api.SceneDef;
import dev.spectronomy.cuelib.api.Shot;
import dev.spectronomy.cuelib.api.Transition;
import dev.spectronomy.cuelib.api.Weather;
import dev.spectronomy.cuelib.scene.Cutscene;
import dev.spectronomy.cuelib.scene.Markers;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Rotations;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * /cuelib, for operators and scene authors:
 * marker, export, check, preview and reload to build a scene; open, join, camera, view, act, mannequin, time, weather,
 * play, leave and close to try it out.
 */
public final class CueCommand {
    private static final SuggestionProvider<CommandSourceStack> SCENES = (c, b) -> SharedSuggestionProvider.suggestResource(
            Stream.concat(Cue.all().stream().map(CueScene::id), c.getSource().getServer().getStructureManager().listTemplates()).distinct(), b);
    private static final SuggestionProvider<CommandSourceStack> OPEN = (c, b) -> SharedSuggestionProvider.suggestResource(Cue.all().stream().map(CueScene::id), b);
    private static final SuggestionProvider<CommandSourceStack> CAMERAS = (c, b) -> {
        CueScene s = Cue.find(ResourceLocationArgument.getId(c, "scene"));
        return SharedSuggestionProvider.suggest(s == null ? List.of() : s.def().cameras().keySet(), b);
    };
    private static final SuggestionProvider<CommandSourceStack> PLACES = (c, b) -> {
        CueScene s = Cue.find(ResourceLocationArgument.getId(c, "scene"));
        return SharedSuggestionProvider.suggest(s == null ? List.of() : s.freePlaces(), b);
    };

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("cuelib").requires(s -> s.hasPermission(2))
                .then(Commands.literal("marker")
                        .then(markerKind("seat")).then(markerKind("spot")).then(markerKind("camera")))
                .then(Commands.literal("export").then(scene(SCENES)
                        .then(Commands.argument("from", BlockPosArgument.blockPos()).then(Commands.argument("to", BlockPosArgument.blockPos())
                                .executes(CueCommand::export)))))
                .then(Commands.literal("check").then(scene(SCENES).executes(CueCommand::check)))
                .then(Commands.literal("open").then(scene(SCENES).executes(c -> { open(c); return 1; })))
                .then(Commands.literal("join").then(scene(SCENES)
                        .executes(c -> join(c, List.of(c.getSource().getPlayerOrException()), null))
                        .then(Commands.argument("players", EntityArgument.players())
                                .executes(c -> join(c, EntityArgument.getPlayers(c, "players"), null))
                                .then(Commands.argument("place", StringArgumentType.word()).suggests(PLACES)
                                        .executes(c -> join(c, EntityArgument.getPlayers(c, "players"), StringArgumentType.getString(c, "place")))))))
                .then(Commands.literal("camera").then(scene(OPEN).then(withTransitions(Commands.argument("camera", StringArgumentType.word()).suggests(CAMERAS)
                        .executes(c -> camera(c, Transition.CUT)), CueCommand::camera))))
                .then(Commands.literal("leave")
                        .executes(c -> leave(c, List.of(c.getSource().getPlayerOrException())))
                        .then(Commands.argument("players", EntityArgument.players()).executes(c -> leave(c, EntityArgument.getPlayers(c, "players")))))
                .then(Commands.literal("close").then(scene(OPEN).executes(CueCommand::close)))
                .then(Commands.literal("list").executes(CueCommand::list))
                .then(Commands.literal("play").then(Commands.argument("cutscene", ResourceLocationArgument.id()).suggests(CUTSCENES)
                        .executes(c -> play(c, List.of(c.getSource().getPlayerOrException())))
                        .then(Commands.argument("players", EntityArgument.players()).executes(c -> play(c, EntityArgument.getPlayers(c, "players"))))))
                .then(Commands.literal("view").then(Commands.argument("players", EntityArgument.players())
                        .then(withTransitions(Commands.literal("shared").executes(c -> view(c, null, Transition.CUT)), (c, t) -> view(c, null, t)))
                        .then(withTransitions(Commands.argument("camera", StringArgumentType.word()).suggests(ALL_CAMERAS)
                                .executes(c -> view(c, StringArgumentType.getString(c, "camera"), Transition.CUT)),
                                (c, t) -> view(c, StringArgumentType.getString(c, "camera"), t)))))
                .then(Commands.literal("act")
                        .then(Commands.literal("place").then(scene(OPEN).then(Commands.argument("place", StringArgumentType.word()).suggests(ALL_PLACES)
                                .then(actArgs(true)))))
                        .then(Commands.argument("players", EntityArgument.players()).then(actArgs(false))))
                .then(Commands.literal("mannequin").then(scene(OPEN).then(Commands.argument("place", StringArgumentType.word()).suggests(ALL_PLACES)
                        .then(Commands.literal("remove").executes(c -> mannequin(c, null)))
                        .then(Commands.argument("skin", StringArgumentType.word()).executes(c -> mannequin(c, StringArgumentType.getString(c, "skin")))))))
                .then(Commands.literal("time").then(scene(OPEN).then(Commands.argument("time", StringArgumentType.word()).suggests(TIMES)
                        .executes(CueCommand::time))))
                .then(Commands.literal("weather").then(scene(OPEN).then(Commands.argument("weather", StringArgumentType.word()).suggests(WEATHERS)
                        .executes(CueCommand::weather))))
                .then(Commands.literal("music").then(scene(OPEN)
                        .then(Commands.literal("stop").executes(c -> music(c, null, 1)))
                        .then(Commands.argument("sound", ResourceLocationArgument.id()).suggests(SOUNDS)
                                .executes(c -> music(c, ResourceLocationArgument.getId(c, "sound"), 1))
                                .then(Commands.argument("volume", FloatArgumentType.floatArg(0, 4))
                                        .executes(c -> music(c, ResourceLocationArgument.getId(c, "sound"),
                                                FloatArgumentType.getFloat(c, "volume")))))))
                .then(Commands.literal("preview")
                        .then(Commands.literal("stop").executes(CueCommand::previewStop))
                        .then(Commands.argument("camera", StringArgumentType.word()).executes(CueCommand::preview)))
                .then(Commands.literal("reload").then(scene(SCENES).executes(CueCommand::reload))));
    }

    private static final SuggestionProvider<CommandSourceStack> CUTSCENES = (c, b) -> SharedSuggestionProvider.suggestResource(Cutscene.all(c.getSource().getServer()), b);
    private static final SuggestionProvider<CommandSourceStack> ALL_CAMERAS = (c, b) -> SharedSuggestionProvider.suggest(
            Cue.all().stream().flatMap(s -> s.def().cameras().keySet().stream()).distinct(), b);
    private static final SuggestionProvider<CommandSourceStack> ALL_PLACES = (c, b) -> {
        CueScene s = Cue.find(ResourceLocationArgument.getId(c, "scene"));
        return SharedSuggestionProvider.suggest(s == null ? List.of() : s.def().places().keySet(), b);
    };
    private static final SuggestionProvider<CommandSourceStack> ACTS = (c, b) -> SharedSuggestionProvider.suggest(
            Stream.concat(Stream.of(Act.Kind.values()).map(k -> k.name().toLowerCase(Locale.ROOT)), Stream.of("reset")), b);
    private static final SuggestionProvider<CommandSourceStack> ITEMS = (c, b) -> SharedSuggestionProvider.suggestResource(BuiltInRegistries.ITEM.keySet(), b);
    private static final SuggestionProvider<CommandSourceStack> TIMES = (c, b) -> SharedSuggestionProvider.suggest(
            Stream.concat(Cutscene.TIMES.keySet().stream(), Stream.of("world")), b);
    private static final SuggestionProvider<CommandSourceStack> WEATHERS = (c, b) -> SharedSuggestionProvider.suggest(
            Stream.concat(Stream.of(Weather.values()).map(w -> w.name().toLowerCase(Locale.ROOT)), Stream.of("world")), b);

    private static final SuggestionProvider<CommandSourceStack> SOUNDS = (c, b) -> SharedSuggestionProvider.suggestResource(BuiltInRegistries.SOUND_EVENT.keySet(), b);

    private interface WithTransition { int run(CommandContext<CommandSourceStack> c, Transition t) throws CommandSyntaxException; }

    /** hangs "cut", "blend [ticks]" and "fade [ticks]" off a node */
    private static <T extends ArgumentBuilder<CommandSourceStack, T>> T withTransitions(T node, WithTransition run) {
        return node
                .then(Commands.literal("cut").executes(c -> run.run(c, Transition.CUT)))
                .then(Commands.literal("blend").executes(c -> run.run(c, Transition.blend(40)))
                        .then(ticks().executes(c -> run.run(c, Transition.blend(IntegerArgumentType.getInteger(c, "ticks"))))))
                .then(Commands.literal("fade").executes(c -> run.run(c, Transition.fade(30)))
                        .then(ticks().executes(c -> run.run(c, Transition.fade(IntegerArgumentType.getInteger(c, "ticks"))))));
    }

    /** &lt;none|wave|lie&gt; [item], for players or for a place */
    private static RequiredArgumentBuilder<CommandSourceStack, String> actArgs(boolean place) {
        return Commands.argument("act", StringArgumentType.word()).suggests(ACTS)
                .executes(c -> act(c, place, null))
                .then(Commands.argument("item", ResourceLocationArgument.id()).suggests(ITEMS)
                        .executes(c -> act(c, place, ResourceLocationArgument.getId(c, "item"))));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, ResourceLocation> scene(SuggestionProvider<CommandSourceStack> suggestions) {
        return Commands.argument("scene", ResourceLocationArgument.id()).suggests(suggestions);
    }

    private static RequiredArgumentBuilder<CommandSourceStack, Integer> ticks() {
        return Commands.argument("ticks", IntegerArgumentType.integer(1, 1200));
    }

    // ---------------------------------------------------------------- building a scene

    /** /cuelib marker seat|spot|camera <name> [settings]: an armor stand where you stand, looking where you look */
    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> markerKind(String kind) {
        return Commands.literal(kind).then(Commands.argument("name", StringArgumentType.greedyString())
                .executes(c -> marker(c, kind, StringArgumentType.getString(c, "name").trim())));
    }

    private static int marker(CommandContext<CommandSourceStack> c, String kind, String name) throws CommandSyntaxException {
        CommandSourceStack s = c.getSource();
        List<String> problems = new ArrayList<>();
        Markers.Marker m = Markers.parse(kind + ":" + name, problems);
        if (m == null) throw fail(String.join("\n", problems)); // a typo now, not at export
        String hold = m.words().get("hold");
        if (hold != null && !BuiltInRegistries.ITEM.containsKey(ResourceLocation.tryParse(hold))) throw fail("there's no item " + hold);
        Vec3 at = s.getPosition();
        Vec2 rot = s.getRotation(); // x is pitch, y is yaw
        ArmorStand stand = new ArmorStand(s.getLevel(), at.x, at.y, at.z);
        stand.setYRot(rot.y);
        stand.setYBodyRot(rot.y);
        stand.setYHeadRot(rot.y);
        stand.setHeadPose(new Rotations(rot.x, 0, 0)); // the head looks where you look, that's the pitch
        stand.setNoGravity(true);
        stand.setCustomName(Component.literal(kind + ":" + name));
        stand.setCustomNameVisible(true);
        s.getLevel().addFreshEntity(stand);
        String hint = kind.equals("camera") ? " (the lens is where your eyes are, /cuelib preview " + name.split(" ")[0] + " to look through it)" : "";
        s.sendSuccess(() -> Component.literal("placed " + kind + ":" + name + hint), false);
        return 1;
    }

    /** /cuelib export <id> <from> <to>: saves the box, with its markers, as a structure. any size, unlike a structure block */
    private static int export(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        CommandSourceStack s = c.getSource();
        ResourceLocation id = ResourceLocationArgument.getId(c, "scene");
        BlockPos a = BlockPosArgument.getLoadedBlockPos(c, "from"), b = BlockPosArgument.getLoadedBlockPos(c, "to");
        //? if >=1.21 {
        BlockPos min = BlockPos.min(a, b), max = BlockPos.max(a, b);
        //?} else {
        /*BlockPos min = new BlockPos(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()));
        BlockPos max = new BlockPos(Math.max(a.getX(), b.getX()), Math.max(a.getY(), b.getY()), Math.max(a.getZ(), b.getZ()));
        *///?}
        StructureTemplate t = s.getServer().getStructureManager().getOrCreate(id);
        t.fillFromWorld(s.getLevel(), min, max.subtract(min).offset(1, 1, 1), true, Blocks.STRUCTURE_VOID);
        t.setAuthor(s.getTextName());
        if (!s.getServer().getStructureManager().save(id)) { s.sendFailure(Component.literal("couldn't write " + id + " to the world's generated folder")); return 0; }
        s.sendSuccess(() -> Component.literal("saved " + id + " (" + (max.getX() - min.getX() + 1) + "x" + (max.getY() - min.getY() + 1) + "x" + (max.getZ() - min.getZ() + 1)
                + ") into the world's generated/" + id.getNamespace() + "/structures folder. to ship it, copy it to data/" + id.getNamespace() + "/structure/ in your mod"), true);
        return check(c);
    }

    /** /cuelib check <id>: reads the scene and lists what's in it, or says what's wrong */
    private static int check(CommandContext<CommandSourceStack> c) {
        ResourceLocation id = ResourceLocationArgument.getId(c, "scene");
        try {
            SceneDef def = Cue.load(c.getSource().getServer(), id);
            String places = def.places().values().stream().map(p -> p.name() + " (" + (p.sit() ? "seat" : "spot")
                    + (p.act().equals(Act.NONE) ? "" : ", " + p.act()) + (p.mannequin() == null ? "" : ", mannequin " + p.mannequin()) + ")").collect(Collectors.joining(", "));
            c.getSource().sendSuccess(() -> Component.literal(id + ": " + def.size().getX() + "x" + def.size().getY() + "x" + def.size().getZ()
                    + "\nplaces: " + (places.isEmpty() ? "none" : places) + "\ncameras: " + String.join(", ", def.cameras().keySet())), false);
            return 1;
        } catch (CueException e) {
            c.getSource().sendFailure(Component.literal(e.getMessage()));
            return 0;
        }
    }

    // ---------------------------------------------------------------- trying it out

    private static CueScene open(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ResourceLocation id = ResourceLocationArgument.getId(c, "scene");
        try {
            boolean was = Cue.find(id) != null;
            CueScene s = Cue.open(c.getSource().getServer(), id);
            if (!was) c.getSource().sendSuccess(() -> Component.literal("opened " + id + " at " + s.origin().toShortString() + " in " + s.level().dimension().location()), true);
            return s;
        } catch (CueException e) {
            throw new com.mojang.brigadier.exceptions.SimpleCommandExceptionType(Component.literal(e.getMessage())).create();
        }
    }

    private static int join(CommandContext<CommandSourceStack> c, Collection<ServerPlayer> players, String place) throws CommandSyntaxException {
        CueScene s = open(c);
        int n = 0;
        for (ServerPlayer p : players) {
            if (place != null ? s.join(p, place) : s.join(p)) n++;
            else c.getSource().sendFailure(Component.literal(p.getScoreboardName() + " didn't fit: " + (place != null ? "place '" + place + "' is taken or missing" : "no free places")));
        }
        int joined = n;
        c.getSource().sendSuccess(() -> Component.literal(joined + " joined " + s.id()), true);
        return joined;
    }

    private static int camera(CommandContext<CommandSourceStack> c, Transition t) throws CommandSyntaxException {
        CueScene s = openScene(c);
        String name = StringArgumentType.getString(c, "camera");
        if (!s.def().cameras().containsKey(name)) throw fail("no camera '" + name + "' in " + s.id() + " (it has " + String.join(", ", s.def().cameras().keySet()) + ")");
        s.camera(name, t);
        c.getSource().sendSuccess(() -> Component.literal(s.id() + ": camera " + name + ", " + t.kind().name().toLowerCase(Locale.ROOT)), false);
        return 1;
    }

    private static int leave(CommandContext<CommandSourceStack> c, Collection<ServerPlayer> players) {
        int n = 0;
        for (ServerPlayer p : players) {
            CueScene s = Cue.sceneOf(p);
            if (s != null) { s.leave(p); n++; }
        }
        int left = n;
        c.getSource().sendSuccess(() -> Component.literal(left + " left their scene"), true);
        return left;
    }

    private static int close(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        CueScene s = openScene(c);
        s.close();
        c.getSource().sendSuccess(() -> Component.literal("closing " + s.id()), true);
        return 1;
    }

    private static int list(CommandContext<CommandSourceStack> c) {
        if (Cue.all().isEmpty()) { c.getSource().sendSuccess(() -> Component.literal("no scenes open"), false); return 0; }
        for (CueScene s : Cue.all()) {
            String who = s.players().stream().map(p -> p.getScoreboardName() + " @ " + s.placeOf(p)).collect(Collectors.joining(", "));
            c.getSource().sendSuccess(() -> Component.literal(s.id() + (s.isOpen() ? "" : " (closing)") + ": " + (who.isEmpty() ? "nobody" : who)), false);
        }
        return Cue.all().size();
    }

    // ---------------------------------------------------------------- what's in the shot

    /** /cuelib play <cutscene> [players]: its own scene, or with no "scene" in the file, wherever the players are */
    private static int play(CommandContext<CommandSourceStack> c, Collection<ServerPlayer> players) throws CommandSyntaxException {
        ResourceLocation id = ResourceLocationArgument.getId(c, "cutscene");
        MinecraftServer server = c.getSource().getServer();
        try {
            if (Cutscene.load(server, id, null).scene() != null) {
                CueScene s = Cue.play(server, id, players);
                c.getSource().sendSuccess(() -> Component.literal("playing " + id + " in " + s.id()), true);
                return 1;
            }
            Set<CueScene> scenes = new LinkedHashSet<>();
            for (ServerPlayer p : players) if (Cue.sceneOf(p) != null) scenes.add(Cue.sceneOf(p));
            if (scenes.isEmpty()) throw fail(id + " has no \"scene\" of its own, and none of them is in a scene");
            for (CueScene s : scenes) s.play(id);
            c.getSource().sendSuccess(() -> Component.literal("playing " + id + " in " + scenes.stream().map(s -> s.id().toString()).collect(Collectors.joining(", "))), true);
            return scenes.size();
        } catch (CueException e) {
            throw fail(e.getMessage());
        }
    }

    /** /cuelib view <players> <camera>|shared: a shot of their own, or back to everyone's */
    private static int view(CommandContext<CommandSourceStack> c, @Nullable String camera, Transition t) throws CommandSyntaxException {
        int n = 0;
        for (ServerPlayer p : EntityArgument.getPlayers(c, "players")) {
            CueScene s = Cue.sceneOf(p);
            if (s == null) continue;
            if (camera == null) s.showShared(p, t);
            else if (s.def().cameras().containsKey(camera)) s.camera(p, camera, t);
            else throw fail("no camera '" + camera + "' in " + s.id() + " (it has " + String.join(", ", s.def().cameras().keySet()) + ")");
            n++;
        }
        if (n == 0) throw fail("none of them is in a scene");
        int count = n;
        c.getSource().sendSuccess(() -> Component.literal(count + (camera == null ? " back on the shared shot" : " looking through " + camera)), false);
        return n;
    }

    /** /cuelib act <players> <act> [item] and /cuelib act place <scene> <place> <act> [item] */
    private static int act(CommandContext<CommandSourceStack> c, boolean place, @Nullable ResourceLocation item) throws CommandSyntaxException {
        String raw = StringArgumentType.getString(c, "act");
        boolean reset = raw.equals("reset") && !place; // back to whatever their place does
        Act.Kind kind = reset ? Act.Kind.NONE : Act.kind(raw);
        if (kind == null) throw fail("act is none, wave or lie" + (place ? "" : " (or reset)") + ", not '" + raw + "'");
        if (item != null && !BuiltInRegistries.ITEM.containsKey(item)) throw fail("there's no item " + item);
        Act act = reset ? null : new Act(kind, item);
        if (place) {
            CueScene s = openScene(c);
            String name = StringArgumentType.getString(c, "place");
            if (!s.def().places().containsKey(name)) throw fail("no place '" + name + "' in " + s.id());
            s.act(name, act);
            c.getSource().sendSuccess(() -> Component.literal(s.id() + " place " + name + ": " + act), false);
            return 1;
        }
        int n = 0;
        for (ServerPlayer p : EntityArgument.getPlayers(c, "players")) {
            CueScene s = Cue.sceneOf(p);
            if (s != null) { s.act(p, act); n++; }
        }
        if (n == 0) throw fail("none of them is in a scene");
        int count = n;
        c.getSource().sendSuccess(() -> Component.literal(count + " now: " + (act == null ? "whatever their place does" : act)), false);
        return n;
    }

    private static int mannequin(CommandContext<CommandSourceStack> c, @Nullable String skin) throws CommandSyntaxException {
        CueScene s = openScene(c);
        String place = StringArgumentType.getString(c, "place");
        if (!s.def().places().containsKey(place)) throw fail("no place '" + place + "' in " + s.id());
        if (skin != null && !skin.matches("[A-Za-z0-9_]{1,16}")) throw fail("'" + skin + "' isn't a player name");
        s.mannequin(place, skin);
        c.getSource().sendSuccess(() -> Component.literal(skin == null ? "no mannequin at " + place : skin + " sits in at " + place + " while it's free"), false);
        return 1;
    }

    private static int time(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        CueScene s = openScene(c);
        String raw = StringArgumentType.getString(c, "time").toLowerCase(Locale.ROOT);
        long t;
        if (raw.equals("world")) t = -1;
        else if (Cutscene.TIMES.containsKey(raw)) t = Cutscene.TIMES.get(raw);
        else try { t = Long.parseLong(raw); } catch (NumberFormatException e) {
            throw fail("time is a number of ticks, world, or one of " + String.join(", ", Cutscene.TIMES.keySet()));
        }
        s.time(t);
        c.getSource().sendSuccess(() -> Component.literal(s.id() + ": time " + (s.time() < 0 ? "of the world" : s.time())), false);
        return 1;
    }

    private static int music(CommandContext<CommandSourceStack> c, @Nullable ResourceLocation sound, float volume) throws CommandSyntaxException {
        CueScene s = openScene(c);
        s.music(sound, volume);
        c.getSource().sendSuccess(() -> Component.literal(s.id() + ": music " + (sound == null ? "stopped" : sound)), false);
        return 1;
    }

    private static int weather(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        CueScene s = openScene(c);
        String raw = StringArgumentType.getString(c, "weather").toLowerCase(Locale.ROOT);
        Weather w = null;
        if (!raw.equals("world")) {
            for (Weather x : Weather.values()) if (x.name().equalsIgnoreCase(raw)) w = x;
            if (w == null) throw fail("weather is clear, rain, snow, thunder or world");
        }
        s.weather(w);
        c.getSource().sendSuccess(() -> Component.literal(s.id() + ": weather " + raw), false);
        return 1;
    }

    // ---------------------------------------------------------------- author tools

    /** /cuelib preview <camera>: look through the nearest camera:<name> marker, before the scene is even exported */
    private static int preview(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        String name = StringArgumentType.getString(c, "camera");
        if (!Network.hasCueLib(p)) throw fail("preview needs cuelib on your side too");
        if (Cue.sceneOf(p) != null) throw fail("you're in a scene, use /cuelib view there (or leave first)");
        Entity best = null;
        Markers.Marker marker = null;
        for (Entity e : p.level().getEntities((Entity) null, p.getBoundingBox().inflate(128), Entity::hasCustomName)) {
            Markers.Marker m = Markers.parse(e.getCustomName().getString(), new ArrayList<>());
            if (m == null || m.kind() != Markers.Kind.CAMERA || !m.name().equals(name)) continue;
            if (best == null || e.distanceToSqr(p) < best.distanceToSqr(p)) { best = e; marker = m; }
        }
        if (best == null) throw fail("no camera:" + name + " marker within 128 blocks");
        float headPitch = best instanceof ArmorStand a ? a.getHeadPose().getX() : best.getXRot();
        CamPose pose = Markers.camera(marker, best.position(), best.getYRot(), headPitch);
        // without your own body in the way: you're probably standing right next to the marker
        Network.send(p, Network.View.play(Shot.still(pose), 0, Transition.fade(16), new CueLook(false, true, false), false));
        c.getSource().sendSuccess(() -> Component.literal("looking through camera:" + name + ". /cuelib preview stop to get out"), false);
        return 1;
    }

    private static int previewStop(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        if (Cue.sceneOf(p) != null) throw fail("you're in a scene, that's its camera");
        Network.send(p, Network.View.stop(Transition.fade(16)));
        return 1;
    }

    /** /cuelib reload <scene>: read the structure again; an open scene gets rebuilt with everyone in it */
    private static int reload(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ResourceLocation id = ResourceLocationArgument.getId(c, "scene");
        try {
            CueScene s = Cue.reload(c.getSource().getServer(), id);
            c.getSource().sendSuccess(() -> Component.literal(s == null ? id + " reads fine (it isn't open, nothing to rebuild)"
                    : "rebuilt " + id + ", " + s.players().size() + " moved over"), true);
            return 1;
        } catch (CueException e) {
            throw fail(e.getMessage());
        }
    }

    private static CueScene openScene(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ResourceLocation id = ResourceLocationArgument.getId(c, "scene");
        CueScene s = Cue.find(id);
        if (s == null) throw fail(id + " isn't open");
        return s;
    }

    private static CommandSyntaxException fail(String message) {
        return new com.mojang.brigadier.exceptions.SimpleCommandExceptionType(Component.literal(message)).create();
    }

    private CueCommand() {}
}
