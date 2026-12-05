package dev.spectronomy.cuelib;

import com.mojang.logging.LogUtils;
import dev.spectronomy.cuelib.api.Cue;
import dev.spectronomy.cuelib.api.CueScene;
import dev.spectronomy.cuelib.api.Ease;
import dev.spectronomy.cuelib.api.Shot;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

/**
 * the server half of gradlew :<node>:runAutotestMp: a dedicated server and two players, Alice and Bob, each in their
 * own game. it runs the steps below, writes step.txt so both players take a screenshot, and waits for both of them
 * (Alice.txt, Bob.txt) before the next. does nothing unless -Dcuelib.autotest=server.
 */
public final class DevServerTest {
    private static final boolean ON = "server".equals(System.getProperty("cuelib.autotest"));
    private static final Path DIR = Path.of(System.getProperty("cuelib.autotest.dir", "."));
    private static final Logger LOG = LogUtils.getLogger();
    private static final String SCENE = "cuelib:example_campfire";

    /** delay: ticks after the commands before the players shoot. action: what they do first (shot, hold_jump, screen) */
    private record Step(String name, int delay, String action, Consumer<MinecraftServer> run) {}

    private static final List<Step> STEPS = List.of(
            new Step("1_together", 60, "shot", s -> cmd(s,
                    "cuelib join " + SCENE + " Alice 1", "cuelib join " + SCENE + " Bob 2",
                    "cuelib act Bob wave", "cuelib act place " + SCENE + " 3 none minecraft:cake")),
            new Step("2_own_view", 30, "shot", s -> cmd(s, "cuelib view Bob wide")),
            new Step("3_night_rain", 80, "shot", s -> cmd(s,
                    "cuelib view Bob shared", "cuelib time " + SCENE + " midnight", "cuelib weather " + SCENE + " rain")),
            new Step("4_snow_lie", 80, "shot", s -> cmd(s,
                    "cuelib weather " + SCENE + " snow", "cuelib time " + SCENE + " noon", "cuelib join " + SCENE + " Alice 4",
                    "cuelib act Bob lie", "cuelib camera " + SCENE + " wide")), // place 4 hides behind the mannequin, bob's in plain view
            new Step("5_path", 50, "shot", s -> {
                cmd(s, "cuelib weather " + SCENE + " clear", "cuelib act Alice reset", "cuelib act Bob reset", "cuelib join " + SCENE + " Alice 1");
                CueScene scene = Cue.find(id(SCENE));
                ServerPlayer bob = s.getPlayerList().getPlayerByName("Bob");
                scene.show(Shot.path(List.of(scene.cameraPose("main"), scene.cameraPose("side"), scene.cameraPose("wide")), 100, Ease.SMOOTH).lookingAt(bob),
                        dev.spectronomy.cuelib.api.Transition.CUT);
            }),
            new Step("6_cutscene", 70, "shot", s -> cmd(s, "cuelib play cuelib:example_intro @a")),
            new Step("7_skip", 0, "hold_jump", s -> {}),
            new Step("8_screen", 20, "screen", s -> {}),
            new Step("9_reload", 40, "shot", s -> cmd(s, "cuelib reload " + SCENE)),
            new Step("10_bob_leaves", 60, "shot", s -> cmd(s, "cuelib leave Bob")),
            new Step("11_close", 60, "shot", s -> cmd(s, "cuelib close " + SCENE)));

    private static int step = -1, ticks, waitingSince;
    private static boolean announced;

    public static void tick(MinecraftServer server) {
        if (!ON) return;
        ticks++;
        if (step == -1) {
            ServerPlayer a = server.getPlayerList().getPlayerByName("Alice"), b = server.getPlayerList().getPlayerByName("Bob");
            if (a == null || b == null || a.tickCount < 60 || b.tickCount < 60) return;
            LOG.info("[cuelib mptest] both here, starting");
            step = 0;
            begin(server);
            return;
        }
        if (step >= STEPS.size()) return;
        Step s = STEPS.get(step);
        if (!announced && ticks - waitingSince >= s.delay) {
            announced = true;
            report(server, s.name);
            write("step.txt", (step + 1) + " " + s.name + " " + s.action + " " + (s.action.equals("hold_jump") ? 70 : 10));
            waitingSince = ticks;
        }
        if (!announced) return;
        String n = String.valueOf(step + 1);
        boolean both = read("Alice.txt").equals(n) && read("Bob.txt").equals(n);
        if (!both && ticks - waitingSince < 1200) return;
        if (!both) LOG.error("[cuelib mptest] {}: the players never answered", s.name);
        report(server, s.name + " after");
        step++;
        if (step < STEPS.size()) begin(server);
        else {
            LOG.info("[cuelib mptest] done");
            write("step.txt", (step + 1) + " done shot 0");
            server.halt(false);
        }
    }

    private static void begin(MinecraftServer server) {
        Step s = STEPS.get(step);
        LOG.info("[cuelib mptest] step {}", s.name);
        try {
            s.run.accept(server);
        } catch (RuntimeException e) {
            LOG.error("[cuelib mptest] {} failed", s.name, e);
        }
        announced = false;
        waitingSince = ticks;
    }

    /** what the server sees, so the log says it too, not just the pictures */
    private static void report(MinecraftServer server, String name) {
        CueScene s = Cue.find(id(SCENE));
        if (s == null) { LOG.info("[cuelib mptest] {}: scene closed", name); return; }
        StringBuilder who = new StringBuilder();
        for (ServerPlayer p : s.players()) {
            who.append(p.getScoreboardName()).append("@").append(s.placeOf(p)).append(" ");
            // the block right under them is in reach for anyone, unless they're in a scene
            //? if >=1.21 {
            if (p.canInteractWithBlock(p.blockPosition().below(), 1)) LOG.error("[cuelib mptest] {}: {} can still touch the scene", name, p.getScoreboardName());
            //?} else
            /*if (!dev.spectronomy.cuelib.scene.Scenes.handsOff(p)) LOG.error("[cuelib mptest] {}: {} can still touch the scene", name, p.getScoreboardName());*/
        }
        LOG.info("[cuelib mptest] {}: players {}time {} weather {} cutscene {} look {}", name, who, s.time(), s.weather(), s.cutscene(), s.look());
    }

    private static void cmd(MinecraftServer server, String... commands) {
        for (String c : commands) {
            LOG.info("[cuelib mptest] /{}", c);
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), c);
        }
    }

    private static ResourceLocation id(String s) { return ResourceLocation.tryParse(s); } // the ids here are all fine

    private static String read(String file) {
        try {
            Path p = DIR.resolve(file);
            return Files.exists(p) ? Files.readString(p).trim() : "";
        } catch (IOException e) { return ""; }
    }

    private static void write(String file, String s) {
        try { Files.writeString(DIR.resolve(file), s); } catch (IOException e) { LOG.error("[cuelib mptest] can't write {}", file, e); }
    }

    private DevServerTest() {}
}
