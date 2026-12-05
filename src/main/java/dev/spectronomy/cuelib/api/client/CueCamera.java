package dev.spectronomy.cuelib.api.client;

import dev.spectronomy.cuelib.Network;
import dev.spectronomy.cuelib.api.CamPose;
import dev.spectronomy.cuelib.api.CueLook;
import dev.spectronomy.cuelib.api.Ease;
import dev.spectronomy.cuelib.api.Shot;
import dev.spectronomy.cuelib.api.Transition;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import dev.spectronomy.cuelib.client.FilmMusic;
import dev.spectronomy.cuelib.client.SceneView;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/**
 * the camera on this client. a server scene drives it on its own, but a client-only cutscene can use it directly:
 *
 * <pre>{@code
 * CueCamera.play(Shot.move(a, b, 100, Ease.SMOOTH), Transition.fade(30), CueLook.FILM);
 * ...
 * CueCamera.stop(Transition.blend(40)); // glides back into the player's eyes
 * }</pre>
 *
 * while it's on, the hud, hand and block outline are gone and the player can't move, look around or click.
 * everything here is for the client thread only.
 */
public final class CueCamera {
    private static boolean on; // the picture comes from us
    private static Shot shot = Shot.still(CamPose.of(Vec3.ZERO, 0, 0));
    private static float shotAt;
    private static CueLook look = CueLook.SCENE;
    // a blend into the current shot (or, while releasing, out of it and back into the player's eyes)
    private static @Nullable CamPose blendFrom;
    private static float blendAt;
    private static Transition blend = Transition.CUT;
    private static boolean releasing;
    // the black over the picture, and what to do once it gets there
    private static float blackFrom, blackTo, blackAt;
    private static int blackTicks;
    private static @Nullable Runnable atBlack;
    private static float barsFrom, barsTo, barsAt;
    // staying black until the world has loaded around the camera (or the player)
    private static boolean waiting, waitAtPlayer;
    private static int waited, quiet, fadeInTicks;
    private static float afterWait; // where the black goes once the world is there (a fade asked for while waiting)
    private static int time; // our own ticks, they stop while the game is paused
    private static @Nullable CamPose lastPose, lastVanilla;
    private static Component subtitle = Component.empty();
    private static int subtitleAt, subtitleTicks;
    private static float offAt = -100; // when the camera went back to the player, for the hud fading back in
    private static final int HUD_FADE = 10;

    // ---------------------------------------------------------------- the api

    /** shows a shot, keeping the current look */
    public static void play(Shot shot, Transition t) { play(shot, t, look, false, 0); }

    public static void play(Shot shot, Transition t, CueLook look) { play(shot, t, look, false, 0); }

    /** a line of text at the bottom of the picture for some ticks, fading in and out. an empty one clears it */
    public static void subtitle(Component text, int ticks) {
        subtitle = text;
        subtitleAt = time;
        subtitleTicks = text.getString().isEmpty() ? 0 : Math.max(1, ticks);
    }

    /** gives the player their own view back. FADE also waits for the world around them, handy right after a teleport */
    public static void stop(Transition t) {
        switch (t.kind()) {
            case CUT -> {
                release();
                waiting = false;
                if (blackTo > 0) fadeTo(0, 10, null);
            }
            case BLEND -> {
                if (!on || lastPose == null) { release(); return; }
                releasing = true;
                blendFrom = lastPose;
                blendAt = time;
                blend = t;
            }
            case FADE -> fadeTo(1, t.ticks() / 2, () -> { release(); startWaiting(true, t.ticks() - t.ticks() / 2); });
        }
    }

    /** black over the picture, 0 to 1. works with the camera off too */
    public static void fade(float black, int ticks) {
        if (waiting) afterWait = black; // still black for the world, this happens after
        else fadeTo(black, ticks, null);
    }

    /**
     * this music instead of the game's, faded in and out, on the music slider. null fades it out and gives the game
     * its music back. the same track again just carries on. a server scene does this with CueScene.music
     */
    public static void music(@Nullable SoundEvent sound, float volume) { FilmMusic.play(sound, volume); }

    /**
     * a client-only cutscene that can be skipped: while the camera is on, the player sees "hold space to skip", and
     * once they've held it, onSkip runs (fade out and stop there, say). null: not skippable any more. server scenes
     * have their own, a cutscene file's "skippable"
     */
    public static void skippable(@Nullable Runnable onSkip) { SceneView.skippableHere(onSkip); }

    /** true while the camera is ours, including the glide back to the player */
    public static boolean active() { return on; }

    public static CueLook look() { return look; }

    public static Shot shot() { return shot; }

    // ---------------------------------------------------------------- how it plays

    private static void play(Shot next, Transition t, CueLook nextLook, boolean waitForWorld, int elapsed) {
        look = nextLook;
        if ((nextLook.bars() ? 1 : 0) != barsTo) { barsFrom = bars(0); barsTo = nextLook.bars() ? 1 : 0; barsAt = time; }
        if (waitForWorld) {
            blackFrom = blackTo = 1;
            blackTicks = 0;
            atBlack = null;
            take(next, elapsed);
            startWaiting(false, 20);
            return;
        }
        if (waiting) { take(next, elapsed); return; } // it's black anyway, no point blending under it
        if (on && !releasing && next.equals(shot)) return; // the same shot: only the look changed
        switch (t.kind()) {
            case CUT -> take(next, elapsed);
            case BLEND -> {
                CamPose from = on ? lastPose : lastVanilla;
                take(next, elapsed);
                if (from != null) { blendFrom = from; blendAt = time; blend = t; }
            }
            case FADE -> fadeTo(1, t.ticks() / 2, () -> { take(next, elapsed + t.ticks() / 2); fadeTo(0, t.ticks() - t.ticks() / 2, null); });
        }
    }

    private static void take(Shot next, int elapsed) {
        on = true;
        releasing = false;
        blendFrom = null;
        shot = next;
        shotAt = time - elapsed;
    }

    private static void release() {
        if (on) offAt = time;
        on = releasing = false;
        blendFrom = null;
    }

    /** from where the black is now to target; the time scales with how far it has to go */
    private static void fadeTo(float target, int ticks, @Nullable Runnable then) {
        float from = black(0);
        int t = Math.round(ticks * Math.abs(target - from));
        blackFrom = from;
        blackTo = target;
        blackAt = time;
        blackTicks = t;
        atBlack = then;
        if (t <= 0 && then != null) { atBlack = null; then.run(); }
    }

    private static void startWaiting(boolean atPlayer, int fadeIn) {
        waiting = true;
        waitAtPlayer = atPlayer;
        waited = quiet = 0;
        fadeInTicks = fadeIn;
        afterWait = 0;
    }

    private static float black(float pt) {
        if (blackTicks <= 0) return blackTo;
        return Mth.lerp(Ease.SMOOTH.apply((time + pt - blackAt) / blackTicks), blackFrom, blackTo);
    }

    private static float bars(float pt) { return Mth.lerp(Ease.SMOOTH.apply((time + pt - barsAt) / 20), barsFrom, barsTo); }

    /** the world around the camera (or the player) has arrived and is built, or we've waited long enough */
    private static boolean worldReady(Minecraft mc) {
        if (mc.screen instanceof ReceivingLevelScreen) { waited = 0; return false; } // still switching dimensions
        if (++waited < 10) return false;
        if (waited > 200) return true; // a slow connection still gets its scene, with whatever has arrived
        Vec3 at = waitAtPlayer ? mc.player.getEyePosition() : shotPose(time, 70).pos();
        if (!chunksAround(mc, at) || !chunksAround(mc, mc.player.position())) { quiet = 0; return false; }
        quiet = mc.levelRenderer.hasRenderedAllSections() ? quiet + 1 : 0;
        return quiet >= 3;
    }

    private static boolean chunksAround(Minecraft mc, Vec3 at) {
        int cx = SectionPos.blockToSectionCoord(at.x), cz = SectionPos.blockToSectionCoord(at.z);
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++)
                if (mc.level.getChunkSource().getChunk(cx + dx, cz + dz, false) == null) return false;
        return true;
    }

    private static void reset() {
        release();
        waiting = false;
        blackFrom = blackTo = 0;
        blackTicks = 0;
        atBlack = null;
        barsFrom = barsTo = 0;
        look = CueLook.SCENE;
        lastPose = lastVanilla = null;
        subtitleTicks = 0;
    }

    // ---------------------------------------------------------------- hooks (mixins and the network)

    @ApiStatus.Internal
    public static void fromServer(Network.View v) {
        switch (v.op()) {
            case PLAY -> play(v.shot(), v.transition(), v.look(), v.waitForWorld(), v.elapsed());
            case STOP -> stop(v.transition());
            case FADE -> fade(v.black(), v.ticks());
        }
    }

    @ApiStatus.Internal
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) { reset(); SceneView.reset(); return; } // logged out
        if (mc.isPaused()) return;
        time++;
        SceneView.tick(mc);
        if (atBlack != null && time - blackAt >= blackTicks) {
            Runnable r = atBlack;
            atBlack = null;
            r.run();
        }
        if (waiting && worldReady(mc)) {
            waiting = false;
            fadeTo(afterWait, fadeInTicks, null);
        }
        if (blendFrom != null && time - blendAt >= blend.ticks()) {
            if (releasing) release();
            else blendFrom = null;
        }
    }

    /** the camera this frame, given where vanilla put it; null leaves vanilla's alone */
    @ApiStatus.Internal
    public static @Nullable CamPose frame(CamPose vanilla, float pt) {
        lastVanilla = vanilla;
        if (!on) return null;
        return lastPose = pose(pt, 70);
    }

    /** the roll of the frame frame() just made. 1.20 turns the view by it itself (GameRendererMixin), its camera has none */
    @ApiStatus.Internal
    public static float roll() { return on && lastPose != null ? lastPose.roll() : 0; }

    /** how much of the hud shows: none while the camera is on, then it fades back in */
    @ApiStatus.Internal
    public static float hudAlpha(float pt) { return on ? 0 : Mth.clamp((time + pt - offAt) / HUD_FADE, 0, 1); }

    /** the field of view this frame, vanilla's when the shot doesn't set one */
    @ApiStatus.Internal
    public static float fov(float vanilla, float pt) {
        if (!on) return vanilla;
        float fov = pose(pt, vanilla).fov();
        return fov > 0 ? fov : vanilla;
    }

    private static CamPose pose(float pt, float playerFov) {
        float now = time + pt;
        if (releasing && blendFrom != null && lastVanilla != null)
            return CamPose.lerp(blendFrom, lastVanilla, blend.ease().apply((now - blendAt) / blend.ticks()), playerFov);
        CamPose p = shotPose(now, playerFov);
        if (blendFrom != null) p = CamPose.lerp(blendFrom, p, blend.ease().apply((now - blendAt) / blend.ticks()), playerFov);
        return p;
    }

    /** the shot at this moment, riding along with and turned towards whatever it follows and looks at */
    private static CamPose shotPose(float now, float playerFov) {
        CamPose p = shot.at(now - shotAt, playerFov);
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return p;
        float pt = now - (float) Math.floor(now);
        if (shot.follow() >= 0) {
            Entity e = mc.level.getEntity(shot.follow());
            if (e != null) p = p.moved(e.getPosition(pt));
        }
        Shot.Target t = shot.lookAt();
        if (t != null) {
            Entity e = t.entity() >= 0 ? mc.level.getEntity(t.entity()) : null;
            if (t.entity() < 0) p = p.facing(t.point());
            else if (e != null) p = p.facing(e.getEyePosition(pt).add(t.point()));
        }
        float k = shot.shake() * mc.options.screenEffectScale().get().floatValue();
        if (k > 0) {
            // hand-held: a slow drift of a few layered waves, never jitter
            float s = now / 20;
            p = new CamPose(p.pos(),
                    p.yaw() + (Mth.sin(s * 0.71f) * 0.6f + Mth.sin(s * 1.37f + 2) * 0.25f) * k,
                    p.pitch() + (Mth.sin(s * 0.53f + 3) * 0.45f + Mth.sin(s * 1.61f + 1) * 0.2f) * k,
                    p.roll() + Mth.sin(s * 0.43f + 5) * 0.3f * k, p.fov());
        }
        return p;
    }

    /** over the world and under any screen: bars, chat (the hud is off), black */
    @ApiStatus.Internal
    public static void overlay(GuiGraphics g, float pt) {
        Minecraft mc = Minecraft.getInstance();
        int w = g.guiWidth(), h = g.guiHeight();
        float bars = bars(pt);
        if (bars > 0.001f) {
            int bh = Math.round(h * 0.12f * bars);
            g.fill(0, 0, w, bh, 0xFF000000);
            g.fill(0, h - bh, w, h, 0xFF000000);
        }
        //? if >=1.21 {
        if (on && look.chat() && !mc.options.hideGui && !mc.gui.getChat().isChatFocused()) { // an open chat screen draws it itself
        //?} else
        /*if (on && look.chat() && !mc.options.hideGui && !(mc.screen instanceof net.minecraft.client.gui.screens.ChatScreen)) {*/
            int mx = Mth.floor(mc.mouseHandler.xpos() * mc.getWindow().getGuiScaledWidth() / mc.getWindow().getScreenWidth());
            int my = Mth.floor(mc.mouseHandler.ypos() * mc.getWindow().getGuiScaledHeight() / mc.getWindow().getScreenHeight());
            //? if >=26.1 {
            /*mc.gui.getChat().extractRenderState(g, mc.font, mc.gui.getGuiTicks(), mx, my, net.minecraft.client.gui.components.ChatComponent.DisplayMode.BACKGROUND, false);
            *///?} else if >=1.21.11 {
            /*mc.gui.getChat().render(g, mc.font, mc.gui.getGuiTicks(), mx, my, false, false);
            *///?} else if >=1.21 {
            mc.gui.getChat().render(g, mc.gui.getGuiTicks(), mx, my, false);
            //?} else
            /*mc.gui.getChat().render(g, mc.gui.getGuiTicks(), mx, my);*/
        }
        drawSubtitle(g, mc, pt, w, h, Math.round(h * 0.12f * bars));
        SceneView.overlay(g, w, h);
        float black = black(pt);
        int dark = Math.round(Mth.clamp(black, 0, 1) * 255) << 24;
        //? if <1.21.6 {
        // the gui still has a depth test here and the chat sits in front at z 50 to 100, so the black goes on with the
        // overlay type, which ignores depth (and writes none, so a screen drawn after it still shows). the flush puts
        // everything before it on screen first: with sodium and friends on 1.21.2-1.21.5 the chat's text came out last
        if (black > 0.001f) {
            g.flush();
            g.fill(net.minecraft.client.renderer.RenderType.guiOverlay(), 0, 0, w, h, dark);
        }
        //?} else
        /*if (black > 0.001f) g.fill(0, 0, w, h, dark);*/
    }

    /** centred above the bottom bar (or the bottom), on a soft dark band, fading in and out over 10 ticks */
    private static void drawSubtitle(GuiGraphics g, Minecraft mc, float pt, int w, int h, int bar) {
        float age = time + pt - subtitleAt;
        if (subtitleTicks <= 0 || age > subtitleTicks) return;
        float a = Mth.clamp(Math.min(age, subtitleTicks - age) / 10, 0, 1);
        if (a < 0.02f) return;
        var lines = mc.font.split(subtitle, Math.min(w - 40, 320));
        int lh = mc.font.lineHeight + 2, y = h - Math.max(bar, 20) - 10 - lines.size() * lh;
        for (var line : lines) {
            int lw = mc.font.width(line), x = (w - lw) / 2;
            g.fill(x - 4, y - 2, x + lw + 4, y + lh - 1, Math.round(a * 0x90) << 24);
            g.drawString(mc.font, line, x, y, 0xFFFFFF | Math.max(4, Math.round(a * 255)) << 24, false);
            y += lh;
        }
    }

    /** nothing going on: no wait, no fade, no blend (the autotest waits for this before its screenshots) */
    @ApiStatus.Internal
    public static boolean settled() {
        return !waiting && atBlack == null && blendFrom == null && time - blackAt >= blackTicks && (blackTo == 0 || blackTo == 1);
    }

    /** the player's own body is in the shot */
    @ApiStatus.Internal
    public static boolean showSelf() { return on && look.self(); }

    private CueCamera() {}
}
