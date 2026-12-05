package dev.spectronomy.cuelib.api;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * what someone at a place is doing: waving, lying down, or just being there, maybe with something in their hand.
 * players with cuelib see it, players without it just see them sit or stand. the held item is only for show,
 * nobody's inventory changes.
 *
 * @param held an item id like minecraft:cake, or null for whatever they really hold
 */
public record Act(Kind kind, @Nullable ResourceLocation held) {
    public enum Kind { NONE, WAVE, LIE }

    public static final Act NONE = new Act(Kind.NONE, null);

    public static Act wave() { return new Act(Kind.WAVE, null); }

    public static Act lie() { return new Act(Kind.LIE, null); }

    /** the same pose with this item in the main hand */
    public Act holding(@Nullable ResourceLocation item) { return new Act(kind, item); }

    /** "wave", "lie" or "none", any case; null for anything else */
    public static @Nullable Kind kind(String name) {
        for (Kind k : Kind.values()) if (k.name().equalsIgnoreCase(name.trim())) return k;
        return null;
    }

    @Override public String toString() { return kind.name().toLowerCase(Locale.ROOT) + (held != null ? " holding " + held : ""); }
}
