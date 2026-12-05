package dev.spectronomy.cuelib.client;

import com.mojang.logging.LogUtils;
import dev.spectronomy.cuelib.api.client.CueCamera;
import dev.spectronomy.cuelib.api.client.CueScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * gradlew :<node>:runAutotest. does what an author and a player would: builds the example campfire, marks its
 * seats and cameras with /cuelib marker, exports it, previews a camera, joins, switches cameras and leaves, with
 * screenshots in run-autotest/<node>/screenshots along the way.
 *
 * with -Dcuelib.autotest=mp it's one of the two players of runAutotestMp instead: it connects to the test server and
 * does what DevServerTest's step file says. does nothing in a normal game.
 */
public final class DevAutotest {
    private static final String CASES = System.getProperty("cuelib.autotest", "");
    private static final Logger LOG = LogUtils.getLogger();
    private static final String SCENE = "cuelib:example_campfire";

    /** camera: whether the cue camera should be on in the screenshot (not checked mid-transition) */
    private record Step(String name, String command, int after, boolean camera) {}

    // each command runs, then a screenshot `after` ticks once everything has settled. a negative one means
    // "this many ticks in", for a frame mid-transition
    private static final List<Step> STEPS = List.of(
            new Step("0_preview", "cuelib preview main", 100, true), // with shaders on (-Pcompat) the fresh build takes a few seconds to show
            new Step("0_own_eyes", "cuelib preview stop", 30, false),
            new Step("1_joined", "cuelib join " + SCENE, 30, true),
            new Step("2_blend_mid", "cuelib camera " + SCENE + " wide blend 60", -30, true),
            new Step("3_wide", "", 20, true),
            new Step("4_fade_mid", "cuelib camera " + SCENE + " main fade 40", -20, true),
            new Step("5_main", "", 20, true),
            // acts go through the player model and renderer, which change a lot between versions
            new Step("5_wave", "cuelib act @s wave minecraft:cake", 20, true),
            new Step("5_lie", "cuelib act @s lie", 20, true),
            new Step("6_leaving", "cuelib leave", -8, true),
            new Step("7_back", "", 40, false));

    private static int phase, step, ticks;
    private static boolean commandSent;

    public static void tick() {
        if (CASES.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        ticks++;
        if (CASES.equals("mp")) { multiplayer(mc); return; }
        if (phase >= 2 && mc.player != null) closeStray(mc); // a pause menu would also stop the world, and us with it
        if (phase == 0 && atTitle(mc)) {
            quietOptions(mc);
            phase = 1;
            //? if >=1.21.9 {
            /*CreateWorldScreen.openFresh(mc, () -> {});
            *///?} else
            CreateWorldScreen.openFresh(mc, mc.screen);
        } else if (phase == 1 && mc.screen instanceof CreateWorldScreen c) {
            phase = 2;
            c.getUiState().setName("cuelib-autotest");
            // presses the create button like a player would. onCreate itself is private, and reflection by its name only
            // works in a dev game: a real one (runAutotestProd) has other names
            for (var w : c.children())
                if (w instanceof net.minecraft.client.gui.components.Button b
                        && b.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
                        && t.getKey().equals("selectWorld.create")) {
                    //? if >=1.21.9 {
                    /*b.onPress(new net.minecraft.client.input.KeyEvent(257, 0, 0));
                    *///?} else
                    b.onPress();
                }
        } else if (phase == 2 && mc.screen instanceof net.minecraft.client.gui.screens.ConfirmScreen) {
            // a player would have to click through this, so it's a failure (it was the "experimental settings" one)
            LOG.error("[cuelib autotest] world creation stopped at a yes/no screen: {}", mc.screen.getTitle().getString());
            mc.stop();
        } else if (phase == 2 && mc.player != null && mc.player.tickCount > 60) {
            phase = 3;
            ticks = 0;
            MinecraftServer server = mc.getSingleplayerServer();
            server.execute(() -> build(server));
        } else if (phase == 3 && ticks > 20) { // the build and export are done by now
            if (step >= STEPS.size()) { LOG.info("[cuelib autotest] done"); mc.stop(); return; }
            Step s = STEPS.get(step);
            if (!commandSent) {
                commandSent = true;
                ticks = 21;
                if (!s.command.isEmpty()) run(mc, s.command);
                return;
            }
            int in = ticks - 21;
            boolean due = s.after < 0 ? in >= -s.after : in >= s.after && CueCamera.settled() && CueCamera.active() == s.camera;
            if (in > 600) LOG.error("[cuelib autotest] {} never settled (camera {}, wanted {})", s.name, CueCamera.active(), s.camera);
            if (due || in > 600) {
                shot(mc, s.name);
                step++;
                commandSent = false;
            }
        }
    }

    /**
     * the first launch of a version shows screens before the title (the narrator question, and whatever later versions
     * add). nobody's there to click them, so anything that isn't the title gets swapped for it
     */
    private static boolean atTitle(Minecraft mc) {
        if (mc.getOverlay() != null || mc.screen == null) return false;
        if (mc.screen instanceof TitleScreen) return true;
        LOG.info("[cuelib autotest] skipping a first-run screen: {}", mc.screen.getClass().getSimpleName());
        mc.setScreen(new TitleScreen());
        return false;
    }

    private static net.minecraft.client.gui.screens.Screen stray;
    private static int strayTicks;

    /**
     * in the world only our own CueScreen and the game's loading screens belong on top. anything else (a mod's warning,
     * the pause menu) would sit in every frame after it with nobody there to close it, so it goes, with a line in the log.
     * a loading screen goes away by itself, so a screen only counts once it's been up for 5 seconds (by name doesn't
     * work: in a real game the classes are called class_434 and the like)
     */
    private static void closeStray(Minecraft mc) {
        var s = mc.screen;
        if (s == null || s instanceof CueScreen) return;
        if (s != stray) { stray = s; strayTicks = 0; }
        if (++strayTicks < 100) return;
        LOG.warn("[cuelib autotest] closing a screen nobody asked for: {} ({})", s.getClass().getName(), s.getTitle().getString());
        mc.setScreen(null);
    }

    private static void quietOptions(Minecraft mc) {
        mc.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0); // silent, the author works alongside
        mc.options.pauseOnLostFocus = false; // two of us side by side, only one has the focus
        mc.options.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE; // no "move with wasd" toast in the frames
        mc.options.joinedFirstServer = true; // nor the "social interactions" one
        mc.options.onboardAccessibility = false; // so the narrator question doesn't come back next time
        mc.options.skipMultiplayerWarning = true;
        mc.options.save();
    }

    private static void run(Minecraft mc, String command) {
        MinecraftServer server = mc.getSingleplayerServer();
        var id = mc.player.getUUID();
        server.execute(() -> server.getCommands().performPrefixedCommand(server.getPlayerList().getPlayer(id).createCommandSourceStack().withPermission(4), command));
        LOG.info("[cuelib autotest] /{}", command);
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), msg -> {});
        LOG.info("[cuelib autotest] screenshot {} (camera {}, look {})", name, CueCamera.active() ? "on" : "off", CueCamera.look());
    }

    // ---------------------------------------------------------------- the example scene

    /** a campfire on a patch of grass, three log benches and a standing spot, 13x9x13, built high above spawn */
    private static void build(MinecraftServer server) {
        ServerLevel level = server.overworld();
        BlockPos spawn = level.getSharedSpawnPos();
        BlockPos o = new BlockPos(spawn.getX() - 6, 150, spawn.getZ() - 6);
        for (int x = 0; x <= 12; x++)
            for (int z = 0; z <= 12; z++) {
                double d = Math.hypot(x - 6, z - 6);
                BlockState ground = d < 1.6 ? Blocks.COARSE_DIRT.defaultBlockState() : d < 2.8 && (x + z) % 3 == 0 ? Blocks.PODZOL.defaultBlockState()
                        : Blocks.GRASS_BLOCK.defaultBlockState();
                level.setBlock(o.offset(x, 0, z), ground, 2);
            }
        level.setBlock(o.offset(6, 1, 6), Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true), 2);
        BlockState alongX = Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X);
        BlockState alongZ = Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z);
        for (int i = 5; i <= 7; i++) {
            level.setBlock(o.offset(i, 1, 3), alongX, 2); // north bench
            level.setBlock(o.offset(3, 1, i), alongZ, 2); // west bench
            level.setBlock(o.offset(9, 1, i), alongZ, 2); // east bench
        }
        level.setBlock(o.offset(10, 1, 1), Blocks.OAK_FENCE.defaultBlockState(), 2); // back corner, behind everyone
        level.setBlock(o.offset(10, 2, 1), Blocks.LANTERN.defaultBlockState(), 2);
        level.setBlock(o.offset(1, 1, 2), Blocks.SHORT_GRASS.defaultBlockState(), 2);
        level.setBlock(o.offset(11, 1, 4), Blocks.POPPY.defaultBlockState(), 2);
        level.setBlock(o.offset(2, 1, 11), Blocks.DANDELION.defaultBlockState(), 2);
        level.setBlock(o.offset(11, 1, 9), Blocks.FERN.defaultBlockState(), 2);
        level.setBlock(o.offset(2, 1, 1), Blocks.SHORT_GRASS.defaultBlockState(), 2);
        level.setBlock(o.offset(4, 1, 10), Blocks.SHORT_GRASS.defaultBlockState(), 2);
        // the markers, placed with the command an author would use
        marker(server, level, o, 6.5, 2, 3.5, 0, 12, "seat 1");                  // on the north log, facing the fire
        marker(server, level, o, 3.5, 2, 6.5, -90, 12, "seat 2");                // west log
        marker(server, level, o, 9.5, 2, 6.5, 90, 12, "seat 3 skin=Notch");      // east log, someone sits in while it's free
        marker(server, level, o, 8.5, 1, 3.5, 34, 8, "spot 4");                  // standing by the north-east corner
        marker(server, level, o, 10.5, 1.88, 12.0, 148, 11, "camera main");      // from the south-east, so the smoke isn't in anyone's face
        marker(server, level, o, 12.0, 5.38, 12.0, 135, 35, "camera wide");      // high in the south-east corner
        marker(server, level, o, 1.0, 1.0, 10.5, -132, 6, "camera side");        // low in the south-west, for paths
        BlockPos to = o.offset(12, 8, 12);
        CommandSourceStack op = server.createCommandSourceStack().withLevel(level).withPermission(4);
        server.getCommands().performPrefixedCommand(op, "cuelib export " + SCENE + " " + o.getX() + " " + o.getY() + " " + o.getZ() + " " + to.getX() + " " + to.getY() + " " + to.getZ());
        LOG.info("[cuelib autotest] built and exported {}", SCENE);
    }

    private static void marker(MinecraftServer server, ServerLevel level, BlockPos o, double x, double y, double z, float yaw, float pitch, String what) {
        CommandSourceStack s = server.createCommandSourceStack().withLevel(level).withPermission(4)
                .withPosition(new Vec3(o.getX() + x, o.getY() + y, o.getZ() + z)).withRotation(new Vec2(pitch, yaw));
        server.getCommands().performPrefixedCommand(s, "cuelib marker " + what);
    }

    // ---------------------------------------------------------------- two players at once (runAutotestMp)

    private static final Path DIR = Path.of(System.getProperty("cuelib.autotest.dir", "."));
    private static String seen = "";
    private static int stepTicks, minTicks, connectAt;
    private static String action = "", stepName = "";
    private static boolean acked = true, wasIn;

    /**
     * DevServerTest writes step.txt as "number name action minTicks". we do the action, wait at least minTicks and
     * until the camera has settled, take a screenshot and write our name's file with the number, so it goes on
     */
    private static void multiplayer(Minecraft mc) {
        if (phase == 0 && atTitle(mc)) {
            quietOptions(mc);
            phase = 1;
        }
        if (phase == 1 && !wasIn && ticks > 20 * 180) { // three minutes and no server: don't sit there forever
            LOG.error("[cuelib mptest] {} never got in, giving up", mc.getUser().getName());
            mc.stop();
            return;
        }
        if (phase == 1 && mc.player == null && ticks >= connectAt && (mc.screen instanceof TitleScreen || mc.screen instanceof DisconnectedScreen)) {
            connectAt = ticks + 100; // the server may not be up yet, try again in a bit
            LOG.info("[cuelib mptest] {} connecting", mc.getUser().getName());
            //? if >=1.21 {
            ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString("localhost:25599"),
                    new ServerData("cuelib test", "localhost:25599", ServerData.Type.OTHER), false, null);
            //?} else {
            /*ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString("localhost:25599"),
                    new ServerData("cuelib test", "localhost:25599", false), false);
            *///?}
        }
        if (mc.player == null) {
            // the server can close before we read "done", and then we'd knock on its door forever
            if (wasIn && ticks % 5 == 0 && read(DIR.resolve("step.txt")).endsWith(" done shot 0")) mc.stop();
            return;
        }
        wasIn = true;
        closeStray(mc);
        if (ticks % 5 == 0) {
            String now = read(DIR.resolve("step.txt"));
            if (!now.isEmpty() && !now.equals(seen)) {
                seen = now;
                String[] parts = now.split(" ");
                stepName = parts[1];
                action = parts[2];
                minTicks = Integer.parseInt(parts[3]);
                stepTicks = 0;
                acked = false;
                LOG.info("[cuelib mptest] {} got step {}", mc.getUser().getName(), now);
                if (stepName.equals("done")) { mc.stop(); return; }
                if (action.equals("screen") && mc.getUser().getName().equals("Alice")) mc.setScreen(new LobbyScreen());
            }
        }
        if (acked) return;
        stepTicks++;
        // holding jump: what a player does to skip a cutscene
        mc.options.keyJump.setDown(action.equals("hold_jump") && stepTicks <= 45);
        if (stepTicks < minTicks || (!CueCamera.settled() && stepTicks < 400)) return;
        String user = mc.getUser().getName();
        shot(mc, user + "_" + stepName);
        if (mc.screen instanceof LobbyScreen) mc.setScreen(null);
        write(DIR.resolve(user + ".txt"), seen.split(" ")[0]);
        acked = true;
    }

    private static String read(Path p) {
        try { return Files.exists(p) ? Files.readString(p).trim() : ""; } catch (IOException e) { return ""; }
    }

    private static void write(Path p, String s) {
        try { Files.writeString(p, s); } catch (IOException e) { LOG.error("[cuelib mptest] can't write {}", p, e); }
    }

    /** what a lobby mod would put over the scene: a title, who's here and a button, with the scene live behind */
    static final class LobbyScreen extends CueScreen {
        LobbyScreen() { super(Component.literal("lobby")); }

        @Override
        protected void init() {
            addRenderableWidget(Button.builder(Component.literal("Ready"), b -> onClose()).bounds(width / 2 - 50, height - 50, 100, 20).build());
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            super.render(g, mouseX, mouseY, partialTick);
            g.drawCenteredString(font, "waiting for players (2/4)", width / 2, 20, 0xFFFFFF);
        }
    }

    private DevAutotest() {}
}
