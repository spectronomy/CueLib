package dev.spectronomy.cuelib.client;

import dev.spectronomy.cuelib.Network;
import dev.spectronomy.cuelib.api.Act;
import dev.spectronomy.cuelib.api.Weather;
import dev.spectronomy.cuelib.api.client.CueCamera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.biome.Biome;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * the rest of what a server scene tells this client, next to the camera: who's doing what, the scene's time and
 * weather, and whether the running cutscene can be skipped. the mixins read it. render thread only.
 */
public final class SceneView {
    private static final int SKIP_HOLD = 30; // ticks of holding jump

    private static Map<Integer, Act> acts = Map.of();
    private static final Map<ResourceLocation, ItemStack> ITEMS = new HashMap<>();
    private static long time = -1;
    private static @Nullable Weather weather;
    private static float rain, thunder; // eased towards the weather, so it doesn't just switch
    private static boolean skippable, skipSent;
    private static int held;
    private static @Nullable Runnable localSkip; // a client-only cutscene skips itself, nothing goes to the server

    // ---------------------------------------------------------------- from the server

    public static void view(Network.View v) { CueCamera.fromServer(v); }

    public static void env(Network.Env e) {
        if (weather == null && e.weather() != null) { rain = 0; thunder = 0; } // starts from clear, not from the world's
        time = e.time();
        weather = e.weather();
    }

    public static void acts(Network.Acts a) { acts = Map.copyOf(a.acts()); }

    public static void subtitle(Network.Subtitle s) { CueCamera.subtitle(s.text(), s.ticks()); }

    public static void sound(Network.Sound s) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(s.id()), s.pitch(), s.volume()));
    }

    public static void music(Network.Music m) {
        FilmMusic.play(m.id() == null ? null : SoundEvent.createVariableRangeEvent(m.id()), m.volume());
    }

    public static void skippable(Network.Skippable s) {
        localSkip = null;
        skippable = s.on();
        skipSent = false;
        held = 0;
    }

    /** CueCamera.skippable: a client-only cutscene, skipped right here */
    public static void skippableHere(@Nullable Runnable onSkip) {
        localSkip = onSkip;
        skippable = onSkip != null;
        skipSent = false;
        held = 0;
    }

    // ---------------------------------------------------------------- for the mixins

    public static @Nullable Act act(int entityId) { return acts.get(entityId); }

    /** the item someone should seem to hold, or null for their real one */
    public static @Nullable ItemStack held(int entityId) {
        Act a = acts.get(entityId);
        if (a == null || a.held() == null) return null;
        return ITEMS.computeIfAbsent(a.held(), id -> new ItemStack(BuiltInRegistries.ITEM.get(id)));
    }

    /** the scene's time of day, -1 for the world's */
    public static long time() { return time; }

    public static @Nullable Weather weather() { return weather; }

    public static float rain() { return rain; }

    public static float thunder() { return thunder; }

    public static @Nullable Biome.Precipitation precipitation() {
        if (weather == null) return null;
        return weather == Weather.SNOW ? Biome.Precipitation.SNOW : rain > 0 ? Biome.Precipitation.RAIN : Biome.Precipitation.NONE;
    }

    // ---------------------------------------------------------------- ticking and drawing

    public static void tick(Minecraft mc) {
        if (weather != null) {
            rain = approach(rain, weather == Weather.CLEAR ? 0 : 1);
            thunder = approach(thunder, weather == Weather.THUNDER ? 1 : 0);
        }
        if (!skippable || skipSent || !CueCamera.active()) return;
        held = mc.screen == null && mc.options.keyJump.isDown() ? held + 1 : Math.max(0, held - 2);
        if (held >= SKIP_HOLD) {
            skipSent = true;
            if (localSkip == null) { Network.sendToServer(new Network.Skip()); return; }
            Runnable r = localSkip;
            skippableHere(null);
            r.run();
        }
    }

    private static float approach(float v, float target) { return v < target ? Math.min(target, v + 0.025f) : Math.max(target, v - 0.025f); }

    /** "hold space to skip" in the corner, with a bar that fills while it's held */
    public static void overlay(GuiGraphics g, int w, int h) {
        if (!skippable || !CueCamera.active()) return;
        Minecraft mc = Minecraft.getInstance();
        Component text = skipSent ? Component.literal("skipping...")
                : Component.literal("hold ").append(mc.options.keyJump.getTranslatedKeyMessage()).append(" to skip");
        int tw = mc.font.width(text), x = w - tw - 12, y = h - 22;
        g.drawString(mc.font, text, x, y, 0xB0FFFFFF, true);
        float k = skipSent ? 1 : Mth.clamp(held / (float) SKIP_HOLD, 0, 1);
        if (k > 0) g.fill(x, y + 11, x + Math.round(tw * k), y + 12, 0xD0FFFFFF);
    }

    public static void reset() {
        acts = Map.of();
        time = -1;
        weather = null;
        skippable = skipSent = false;
        held = 0;
        localSkip = null;
        FilmMusic.reset();
    }

    private SceneView() {}
}
