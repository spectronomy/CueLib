package dev.spectronomy.cuelib.scene;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import dev.spectronomy.cuelib.Network;
import dev.spectronomy.cuelib.api.Act;
import dev.spectronomy.cuelib.api.CamPose;
import dev.spectronomy.cuelib.api.CueException;
import dev.spectronomy.cuelib.api.CueLook;
import dev.spectronomy.cuelib.api.Ease;
import dev.spectronomy.cuelib.api.SceneDef;
import dev.spectronomy.cuelib.api.Shot;
import dev.spectronomy.cuelib.api.Transition;
import dev.spectronomy.cuelib.api.Weather;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
//? if >=1.21 {
import com.mojang.serialization.JsonOps;
import net.minecraft.network.chat.ComponentSerialization;
//?}
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * a cutscene file, data/&lt;namespace&gt;/cuelib/cutscene/&lt;path&gt;.json: a scene and a list of steps. it's read
 * fresh on every play, so /reload picks up an edited file. the format is in docs/cutscenes.md.
 */
public final class Cutscene {
    /** runs one step and says how many ticks to wait before the next. skipping: as fast and quiet as it can */
    interface Step { int run(ActiveScene s, boolean skipping); }

    public record Def(ResourceLocation id, @Nullable ResourceLocation scene, boolean skippable, boolean close, List<Step> steps) {}

    /** named times of day, the same ones /cuelib time takes */
    public static final Map<String, Long> TIMES =Map.of("day", 1000L, "noon", 6000L, "sunset", 12000L, "night", 13000L, "midnight", 18000L, "sunrise", 23000L);

    /** check: the scene it runs in, to find wrong camera and place names before anything runs (null: don't check) */
    public static Def load(MinecraftServer server, ResourceLocation id, @Nullable SceneDef check) throws CueException {
        ResourceLocation file = ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "cuelib/cutscene/" + id.getPath() + ".json");
        Optional<Resource> res = server.getResourceManager().getResource(file);
        if (res.isEmpty()) throw new CueException("can't find cutscene " + id + ". put it in data/" + id.getNamespace() + "/cuelib/cutscene/" + id.getPath() + ".json");
        JsonObject root;
        try (Reader in = res.get().openAsReader()) {
            root = GsonHelper.parse(in);
        } catch (IOException | JsonParseException e) {
            throw new CueException("cutscene " + id + " isn't valid json: " + e.getMessage());
        }
        return parse(id, root, check, server.registryAccess());
    }

    /** every cutscene file the server has, for suggestions */
    public static List<ResourceLocation> all(MinecraftServer server) {
        List<ResourceLocation> out = new ArrayList<>();
        for (ResourceLocation f : server.getResourceManager().listResources("cuelib/cutscene", f -> f.getPath().endsWith(".json")).keySet()) {
            String p = f.getPath();
            out.add(ResourceLocation.fromNamespaceAndPath(f.getNamespace(), p.substring("cuelib/cutscene/".length(), p.length() - ".json".length())));
        }
        return out;
    }

    public static Def parse(ResourceLocation id, JsonObject root, @Nullable SceneDef check, HolderLookup.Provider registries) throws CueException {
        Parser p = new Parser(check, registries);
        ResourceLocation scene = root.has("scene") ? p.id(root, "scene", "the cutscene") : null;
        boolean skippable = root.has("skippable") ? GsonHelper.getAsBoolean(root, "skippable") : true;
        String end = root.has("end") ? GsonHelper.getAsString(root, "end") : "close";
        if (!end.equals("close") && !end.equals("stay")) p.problems.add("\"end\" is \"close\" (everyone goes back) or \"stay\" (they stay in the scene), not \"" + end + "\"");
        List<Step> steps = new ArrayList<>();
        // the top-level time, weather and look are just the first steps
        for (String k : List.of("look", "time", "weather")) if (root.has(k)) steps.add(p.step(root, k, "the cutscene's \"" + k + "\""));
        JsonArray list = root.has("steps") && root.get("steps").isJsonArray() ? root.getAsJsonArray("steps") : null;
        if (list == null) p.problems.add("no \"steps\": [ ... ] list");
        else for (int i = 0; i < list.size(); i++) {
            String where = "step " + (i + 1);
            if (!list.get(i).isJsonObject()) { p.problems.add(where + ": should be an object like {\"camera\": \"main\"}"); continue; }
            JsonObject o = list.get(i).getAsJsonObject();
            String kind = null;
            for (String k : KINDS) if (o.has(k)) { kind = k; break; }
            if (kind == null) { p.problems.add(where + ": don't know what it does, it needs one of " + String.join(", ", KINDS)); continue; }
            Step s = p.step(o, kind, where);
            if (s != null) steps.add(s);
        }
        if (!p.problems.isEmpty()) throw new CueException("cutscene " + id + ":\n- " + String.join("\n- ", p.problems));
        return new Def(id, scene, skippable, end.equals("close"), List.copyOf(steps));
    }

    /** "wait" comes last: it's a step on its own, but also an option of every other step */
    private static final List<String> KINDS = List.of("camera", "path", "subtitle", "sound", "act", "time", "weather", "look", "command", "mannequin", "fade", "music", "wait");

    private static final class Parser {
        final @Nullable SceneDef check;
        final HolderLookup.Provider registries;
        final List<String> problems = new ArrayList<>();

        Parser(@Nullable SceneDef check, HolderLookup.Provider registries) {
            this.check = check;
            this.registries = registries;
        }

        @Nullable Step step(JsonObject o, String kind, String where) {
            int before = problems.size();
            Step s;
            int wait; // what the step waits by default: as long as it takes
            try {
                switch (kind) {
                    case "camera" -> {
                        String name = camera(GsonHelper.getAsString(o, "camera"), where);
                        Transition t = transition(o, where);
                        Aim aim = aim(o, where);
                        wait = t.ticks();
                        s = (sc, skip) -> { sc.showAll(aim.apply(sc, Shot.still(sc.cameraPose(name))), skip ? Transition.CUT : t, 0); return t.ticks(); };
                    }
                    case "path" -> {
                        JsonArray names = GsonHelper.getAsJsonArray(o, "path");
                        List<String> cams = new ArrayList<>();
                        for (JsonElement e : names) cams.add(camera(e.getAsString(), where));
                        if (cams.size() < 2) problems.add(where + ": a path needs at least two cameras");
                        int ticks = Math.max(1, GsonHelper.getAsInt(o, "ticks", 100));
                        Ease ease = ease(o, where);
                        boolean back = GsonHelper.getAsBoolean(o, "there_and_back", false);
                        Transition t = transition(o, where);
                        Aim aim = aim(o, where);
                        wait = back ? ticks * 2 : ticks;
                        s = (sc, skip) -> {
                            List<CamPose> points = new ArrayList<>();
                            for (String c : cams) points.add(sc.cameraPose(c));
                            Shot shot = Shot.path(points, ticks, ease);
                            if (back) shot = shot.thereAndBack();
                            sc.showAll(aim.apply(sc, shot), skip ? Transition.CUT : t, skip && !back ? ticks : 0); // skipping lands at the end
                            return back ? ticks * 2 : ticks;
                        };
                    }
                    case "wait" -> {
                        wait = GsonHelper.getAsInt(o, "wait");
                        s = (sc, skip) -> 0;
                    }
                    case "subtitle" -> {
                        //? if >=1.21 {
                        Component text = ComponentSerialization.CODEC.parse(registries.createSerializationContext(JsonOps.INSTANCE), o.get("subtitle")).getOrThrow(JsonParseException::new);
                        //?} else {
                        /*Component text = Component.Serializer.fromJson(o.get("subtitle"));
                        if (text == null) throw new JsonParseException("no text");
                        *///?}
                        int ticks = Math.max(1, GsonHelper.getAsInt(o, "ticks", 60));
                        wait = 0;
                        s = (sc, skip) -> { if (!skip) for (ServerPlayer p : sc.viewers()) Network.subtitle(p, text, ticks); return 0; };
                    }
                    case "sound" -> {
                        ResourceLocation sound = id(o, "sound", where);
                        float volume = GsonHelper.getAsFloat(o, "volume", 1), pitch = GsonHelper.getAsFloat(o, "pitch", 1);
                        wait = 0;
                        s = (sc, skip) -> { if (!skip) for (ServerPlayer p : sc.viewers()) Network.sound(p, sound, volume, pitch); return 0; };
                    }
                    case "act" -> {
                        String k = GsonHelper.getAsString(o, "act");
                        Act.Kind ak = Act.kind(k);
                        if (ak == null) problems.add(where + ": \"act\" is wave, lie or none, not \"" + k + "\"");
                        ResourceLocation held = o.has("hold") ? item(o, where) : null;
                        Act act = new Act(ak == null ? Act.Kind.NONE : ak, held);
                        String place = o.has("place") ? place(GsonHelper.getAsString(o, "place"), where) : null; // none: every place
                        wait = 0;
                        s = (sc, skip) -> {
                            for (String pl : place != null ? List.of(place) : sc.def().places().keySet()) sc.act(pl, act);
                            return 0;
                        };
                    }
                    case "time" -> {
                        long time = time(o.get("time"), where);
                        wait = 0;
                        s = (sc, skip) -> { sc.time(time); return 0; };
                    }
                    case "weather" -> {
                        String w = GsonHelper.getAsString(o, "weather").toLowerCase(Locale.ROOT);
                        Weather weather = w.equals("world") ? null : parseEnum(Weather.class, w, where + ": \"weather\"");
                        wait = 0;
                        s = (sc, skip) -> { sc.weather(weather); return 0; };
                    }
                    case "look" -> {
                        CueLook look = look(o.get("look"), where);
                        wait = 0;
                        s = (sc, skip) -> { sc.look(look); return 0; };
                    }
                    case "command" -> {
                        String cmd = GsonHelper.getAsString(o, "command");
                        String as = GsonHelper.getAsString(o, "as", "server");
                        if (!as.equals("server") && !as.equals("players")) problems.add(where + ": \"as\" is \"server\" (once) or \"players\" (once for each of them), not \"" + as + "\"");
                        boolean each = as.equals("players");
                        wait = 0;
                        s = (sc, skip) -> { sc.runCommand(cmd, each); return 0; }; // runs when skipping too, it might matter for the game
                    }
                    case "mannequin" -> {
                        JsonElement e = o.get("mannequin");
                        String skin = e.isJsonNull() ? null : e.getAsString();
                        if (skin != null && !skin.matches("[A-Za-z0-9_]{1,16}")) problems.add(where + ": \"" + skin + "\" isn't a player name");
                        String place = place(GsonHelper.getAsString(o, "place"), where);
                        wait = 0;
                        s = (sc, skip) -> { sc.mannequin(place, skin); return 0; };
                    }
                    case "fade" -> {
                        float black = GsonHelper.getAsFloat(o, "fade");
                        int ticks = Math.max(1, GsonHelper.getAsInt(o, "ticks", 20));
                        wait = ticks;
                        s = (sc, skip) -> { if (!skip) sc.fade(black, ticks); return ticks; };
                    }
                    case "music" -> {
                        ResourceLocation music = o.get("music").isJsonNull() ? null : id(o, "music", where);
                        float volume = GsonHelper.getAsFloat(o, "volume", 1);
                        wait = 0;
                        s = (sc, skip) -> { sc.music(music, volume); return 0; }; // it's the scene's state, so skipping still sets it
                    }
                    default -> throw new IllegalStateException(kind);
                }
            } catch (JsonParseException | IllegalStateException | ClassCastException | UnsupportedOperationException e) {
                problems.add(where + ": " + e.getMessage());
                return null;
            }
            if (problems.size() > before) return null;
            int w = o.has("wait") && !kind.equals("wait") ? GsonHelper.getAsInt(o, "wait") : wait;
            Step inner = s;
            return (sc, skip) -> { inner.run(sc, skip); return w; };
        }

        String camera(String name, String where) {
            if (check != null && !check.cameras().containsKey(name))
                problems.add(where + ": " + check.id() + " has no camera '" + name + "' (it has " + String.join(", ", check.cameras().keySet()) + ")");
            return name;
        }

        String place(String name, String where) {
            if (check != null && !check.places().containsKey(name))
                problems.add(where + ": " + check.id() + " has no place '" + name + "' (it has " + String.join(", ", check.places().keySet()) + ")");
            return name;
        }

        ResourceLocation id(JsonObject o, String key, String where) {
            String raw = GsonHelper.getAsString(o, key);
            ResourceLocation id = ResourceLocation.tryParse(raw);
            if (id == null) { problems.add(where + ": \"" + raw + "\" isn't an id like minecraft:cake"); return ResourceLocation.fromNamespaceAndPath("minecraft", "air"); }
            return id;
        }

        ResourceLocation item(JsonObject o, String where) {
            ResourceLocation id = id(o, "hold", where);
            if (!BuiltInRegistries.ITEM.containsKey(id)) problems.add(where + ": there's no item " + id);
            return id;
        }

        Transition transition(JsonObject o, String where) {
            String kind = GsonHelper.getAsString(o, "transition", "cut").toLowerCase(Locale.ROOT);
            int ticks = kind.equals("fade") ? 30 : 40;
            if (o.has("camera")) ticks = GsonHelper.getAsInt(o, "ticks", ticks); // a path's ticks are its own length
            return switch (kind) {
                case "cut" -> Transition.CUT;
                case "blend" -> Transition.blend(ticks);
                case "fade" -> Transition.fade(ticks);
                default -> { problems.add(where + ": \"transition\" is cut, blend or fade, not \"" + kind + "\""); yield Transition.CUT; }
            };
        }

        Ease ease(JsonObject o, String where) {
            return o.has("ease") ? parseEnum(Ease.class, GsonHelper.getAsString(o, "ease"), where + ": \"ease\"") : Ease.SMOOTH;
        }

        long time(JsonElement e, String where) {
            if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber()) return Math.floorMod(e.getAsLong(), 24000L);
            String s = e.getAsString().toLowerCase(Locale.ROOT);
            if (s.equals("world")) return -1;
            Long t = TIMES.get(s);
            if (t == null) { problems.add(where + ": time is a number of ticks, \"world\" or one of " + String.join(", ", TIMES.keySet())); return -1; }
            return t;
        }

        CueLook look(JsonElement e, String where) {
            if (e.isJsonObject()) {
                JsonObject o = e.getAsJsonObject();
                return new CueLook(GsonHelper.getAsBoolean(o, "self", false), GsonHelper.getAsBoolean(o, "chat", false), GsonHelper.getAsBoolean(o, "bars", false));
            }
            return switch (e.getAsString().toLowerCase(Locale.ROOT)) {
                case "scene" -> CueLook.SCENE;
                case "film" -> CueLook.FILM;
                default -> { problems.add(where + ": \"look\" is \"scene\", \"film\" or {\"self\": .., \"chat\": .., \"bars\": ..}"); yield CueLook.SCENE; }
            };
        }

        /** "look_at" and "follow": "place:&lt;name&gt;" (whoever is there) or [x, y, z] from the scene's corner; and "shake" */
        Aim aim(JsonObject o, String where) {
            Function<ActiveScene, Shot.Target> lookAt = o.has("look_at") ? target(o.get("look_at"), where + ": \"look_at\"") : null;
            Function<ActiveScene, Shot.Target> follow = o.has("follow") ? target(o.get("follow"), where + ": \"follow\"") : null;
            float shake = GsonHelper.getAsFloat(o, "shake", 0);
            if (shake < 0) problems.add(where + ": \"shake\" can't be below 0");
            return (sc, shot) -> {
                Shot.Target at = lookAt == null ? null : lookAt.apply(sc);
                int f = follow == null ? -1 : follow.apply(sc).entity();
                return new Shot(shot.points(), shot.ticks(), shot.ease(), shot.pingPong(), at, f, Math.max(0, shake));
            };
        }

        Function<ActiveScene, Shot.Target> target(JsonElement e, String where) {
            if (e.isJsonArray()) {
                JsonArray a = e.getAsJsonArray();
                Vec3 v = new Vec3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
                return sc -> new Shot.Target(-1, Vec3.atLowerCornerOf(sc.origin()).add(v));
            }
            String s = e.getAsString();
            if (!s.startsWith("place:")) { problems.add(where + " is \"place:<name>\" or [x, y, z]"); return sc -> new Shot.Target(-1, Vec3.ZERO); }
            String place = place(s.substring("place:".length()), where);
            return sc -> sc.target(place);
        }

        <E extends Enum<E>> E parseEnum(Class<E> type, String raw, String what) {
            for (E v : type.getEnumConstants()) if (v.name().equalsIgnoreCase(raw)) return v;
            List<String> names = new ArrayList<>();
            for (E v : type.getEnumConstants()) names.add(v.name().toLowerCase(Locale.ROOT));
            problems.add(what + " is one of " + String.join(", ", names) + ", not \"" + raw + "\"");
            return type.getEnumConstants()[0];
        }
    }

    private interface Aim { Shot apply(ActiveScene s, Shot shot); }

    private Cutscene() {}
}
