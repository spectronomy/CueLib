package dev.spectronomy.cuelib;

import com.google.gson.JsonParser;
import dev.spectronomy.cuelib.api.Act;
import dev.spectronomy.cuelib.api.CamPose;
import dev.spectronomy.cuelib.api.CueException;
import dev.spectronomy.cuelib.api.Ease;
import dev.spectronomy.cuelib.api.SceneDef;
import dev.spectronomy.cuelib.api.Shot;
import dev.spectronomy.cuelib.scene.Cutscene;
import dev.spectronomy.cuelib.scene.Markers;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** gradlew selfTest (also part of check): the parts that don't need a running game */
public final class SelfTest {
    public static void main(String[] args) throws Exception {
        markers();
        sceneBuild();
        motion();
        cutscene();
        System.out.println("selfTest ok");
    }

    private static void markers() {
        List<String> problems = new ArrayList<>();
        Markers.Marker m = Markers.parse("camera:main fov=50 pitch=-10.5", problems);
        check(m != null && m.kind() == Markers.Kind.CAMERA && m.name().equals("main") && m.params().get("fov") == 50f && m.params().get("pitch") == -10.5f, "camera with settings");
        check(Markers.parse("SEAT: host", problems).kind() == Markers.Kind.SEAT, "prefix in any case, space after the colon");
        check(Markers.parse("Bob the dog", problems) == null && problems.isEmpty(), "a plain name is not a marker and not a problem");
        check(Markers.parse("seat:", problems) == null && problems.size() == 1, "a marker without a name is a problem");
        check(Markers.parse("seat:1 fov=40", problems) == null && problems.size() == 2, "seats have no fov");
        check(Markers.parse("camera:main foc=40", problems) == null && problems.get(2).contains("no setting 'foc'"), "a typo says which setting");
        check(Markers.natural("seat2", "seat10") < 0 && Markers.natural("b", "a") > 0 && Markers.natural("1", "01") != 0, "natural order");
        Markers.Marker w = Markers.parse("seat:3 act=wave hold=minecraft:cake skin=Notch pitch=4", problems);
        check(w != null && w.words().equals(java.util.Map.of("act", "wave", "hold", "minecraft:cake", "skin", "Notch")) && w.params().get("pitch") == 4f, "seat words and numbers");
        int before = problems.size();
        check(Markers.parse("seat:1 act=dance", problems) == null && problems.get(before).contains("wave, lie or none"), "a wrong act says what it can be");
        check(Markers.parse("camera:main skin=Notch", problems) == null && problems.get(before + 1).contains("no setting 'skin'"), "cameras have no skin");
        check(Markers.parse("seat:1 pitch=up", problems) == null && problems.get(before + 2).contains("a number"), "numbers stay numbers");
        check(Markers.parse("seat:1 skin=not-a-name", problems) == null && problems.get(before + 3).contains("a player name"), "skins are player names");
    }

    private static void sceneBuild() throws Exception {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("test", "scene");
        List<Markers.Placed> placed = List.of(
                placed("seat:10", 1, 2, 3, 90, 5), placed("seat:2 act=lie skin=Notch", 0, 0, 0, 0, 0), placed("camera:main fov=60", 4, 0, 4, 180, 20));
        SceneDef def = Markers.build(id, new Vec3i(5, 5, 5), placed, List.of());
        check(def.places().keySet().stream().toList().equals(List.of("2", "10")), "places in natural order");
        check(def.places().get("10").sit() && def.places().get("10").pitch() == 5 && def.places().get("10").yaw() == 90, "seat keeps yaw and head pitch");
        check(def.places().get("2").act().kind() == Act.Kind.LIE && "Notch".equals(def.places().get("2").mannequin()) && def.places().get("10").act().equals(Act.NONE), "acts and mannequins come from the words");
        CamPose cam = def.cameras().get("main");
        check(cam.pos().equals(new Vec3(4, Markers.EYES, 4)) && cam.fov() == 60 && cam.pitch() == 20, "camera lens at eye height");
        try {
            Markers.build(id, Vec3i.ZERO, List.of(placed("seat:1", 0, 0, 0, 0, 0), placed("spot:1", 0, 0, 0, 0, 0)), List.of());
            check(false, "no cameras and a duplicate name must fail");
        } catch (CueException e) {
            check(e.getMessage().contains("two places named '1'") && e.getMessage().contains("no camera markers"), "every problem is listed: " + e.getMessage());
        }
    }

    private static void motion() {
        CamPose a = new CamPose(Vec3.ZERO, 170, 0, 0, 0), b = new CamPose(new Vec3(10, 0, 0), -170, 10, 0, 50);
        CamPose mid = CamPose.lerp(a, b, 0.5f, 70);
        check(Math.abs(mid.yaw() - 180) < 1e-3 && mid.pos().x == 5 && mid.fov() == 60, "yaw the short way round, fov 0 counts as the player's: " + mid);
        check(CamPose.lerp(a, a, 0.5f, 70).fov() == 0, "two player fovs stay the player's");
        Shot s = Shot.move(a, b, 20, Ease.LINEAR).thereAndBack();
        check(s.at(30, 70).pos().x == 5 && s.at(40, 70).pos().x == 0 && s.at(20, 70).pos().x == 10, "ping-pong goes there and back");
        check(Shot.move(a, b, 20, Ease.LINEAR).at(500, 70).pos().x == 10, "a plain move stops at its end");
        check(Ease.SMOOTH.apply(0) == 0 && Ease.SMOOTH.apply(1) == 1 && Ease.OUT.apply(2) == 1, "eases are clamped 0..1");
        CamPose p0 = CamPose.of(Vec3.ZERO, 0, 0), p1 = CamPose.of(new Vec3(10, 0, 0), 0, 0), p2 = CamPose.of(new Vec3(10, 0, 10), 0, 0);
        Shot path = Shot.path(List.of(p0, p1, p2), 100, Ease.LINEAR);
        check(path.at(0, 70).pos().distanceTo(p0.pos()) < 1e-3 && path.at(50, 70).pos().distanceTo(p1.pos()) < 1e-3 && path.at(100, 70).pos().distanceTo(p2.pos()) < 1e-3,
                "a path goes through every point: " + path.at(50, 70).pos());
        check(Math.abs(p0.facing(new Vec3(0, 0, 5)).yaw()) < 1e-3 && Math.abs(p0.facing(new Vec3(5, 0, 0)).yaw() + 90) < 1e-3
                && Math.abs(p0.facing(new Vec3(0, 5, 5)).pitch() + 45) < 1e-3, "facing: +z is yaw 0, +x is -90, up is negative pitch");
    }

    private static void cutscene() throws Exception {
        SceneDef def = Markers.build(ResourceLocation.fromNamespaceAndPath("test", "scene"), Vec3i.ZERO,
                List.of(placed("seat:1", 0, 0, 0, 0, 0), placed("camera:main", 0, 0, 0, 0, 0), placed("camera:wide", 5, 0, 0, 0, 0)), List.of());
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("test", "intro");
        // no subtitles or held items in here: those need the game's registries, which a plain program doesn't have
        Cutscene.Def ok = Cutscene.parse(id, JsonParser.parseString("""
                {"scene": "test:scene", "skippable": false, "end": "stay", "time": "night",
                 "steps": [{"camera": "main", "transition": "fade", "ticks": 20}, {"path": ["main", "wide"], "ticks": 50, "look_at": "place:1", "shake": 0.5},
                           {"act": "wave", "place": "1"}, {"wait": 10}, {"weather": "snow"}, {"mannequin": null, "place": "1"}, {"fade": 1},
                           {"music": "minecraft:music.menu", "volume": 0.5}, {"music": null}]}
                """).getAsJsonObject(), def, null);
        check(ok.steps().size() == 10 && !ok.skippable() && !ok.close() && ok.scene().getPath().equals("scene"), "a good cutscene reads: " + ok);
        try {
            Cutscene.parse(id, JsonParser.parseString("""
                    {"steps": [{"camera": "nope"}, {"path": ["main"]}, {"act": "dance", "place": "9"}, {"frobnicate": 1}, {"time": "teatime"}, {"camera": "main", "shake": -1}]}
                    """).getAsJsonObject(), def, null);
            check(false, "a broken cutscene must fail");
        } catch (CueException e) {
            String m = e.getMessage();
            check(m.contains("step 1: test:scene has no camera 'nope'") && m.contains("step 2: a path needs at least two") && m.contains("wave, lie or none, not \"dance\"")
                    && m.contains("no place '9'") && m.contains("step 4: don't know what it does") && m.contains("step 5: time is") && m.contains("step 6: \"shake\" can't be below 0"), "every problem is listed: " + m);
        }
    }

    private static Markers.Placed placed(String name, double x, double y, double z, float yaw, float pitch) {
        return new Markers.Placed(Markers.parse(name, new ArrayList<>()), new Vec3(x, y, z), yaw, pitch);
    }

    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }
}
