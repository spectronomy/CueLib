package dev.spectronomy.cuelib.api;

import dev.spectronomy.cuelib.scene.Markers;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

/**
 * a scene: named places for players and named cameras, everything relative to the scene's origin (its lowest
 * corner). usually it comes out of a structure file (Cue.load), but you can build one in code too, for a place
 * that's already in the world, like a village or a boss arena.
 *
 * places and cameras are sorted by name the way people count (2 before 10), and free places get handed out in
 * that order.
 */
public record SceneDef(ResourceLocation id, Vec3i size, Map<String, Place> places, Map<String, CamPose> cameras) {
    /**
     * where one player goes. sit: they ride an invisible seat there and get the sitting pose, else they stand.
     * act: what whoever is here does (wave, lie, hold something). mannequin: a player name whose skin sits in for
     * a real player while the place is free, or null.
     */
    public record Place(String name, Vec3 pos, float yaw, float pitch, boolean sit, Act act, @Nullable String mannequin) {
        public Place {
            if (act == null) act = Act.NONE;
        }
    }

    public SceneDef {
        places = Collections.unmodifiableMap(sorted(places));
        cameras = Collections.unmodifiableMap(sorted(cameras));
    }

    private static <V> Map<String, V> sorted(Map<String, V> m) {
        Map<String, V> out = new TreeMap<>(Markers::natural);
        out.putAll(m);
        return out;
    }

    public static Builder builder(ResourceLocation id) { return new Builder(id); }

    public static final class Builder {
        private final ResourceLocation id;
        private final Map<String, Place> places = new TreeMap<>(Markers::natural);
        private final Map<String, CamPose> cameras = new TreeMap<>(Markers::natural);
        private Vec3i size = Vec3i.ZERO;

        private Builder(ResourceLocation id) { this.id = id; }

        /** a sitting place; pos is where their seat is (the top of the block they sit on) */
        public Builder seat(String name, Vec3 pos, float yaw, float pitch) { return place(new Place(name, pos, yaw, pitch, true, Act.NONE, null)); }

        /** a standing place; pos is where their feet are */
        public Builder spot(String name, Vec3 pos, float yaw, float pitch) { return place(new Place(name, pos, yaw, pitch, false, Act.NONE, null)); }

        /** any place, with its act and mannequin */
        public Builder place(Place place) { places.put(place.name(), place); return this; }

        /** a camera; the pose's pos is the lens itself */
        public Builder camera(String name, CamPose pose) { cameras.put(name, pose); return this; }

        public Builder size(Vec3i size) { this.size = size; return this; }

        public SceneDef build() throws CueException {
            if (cameras.isEmpty()) throw new CueException("scene " + id + " has no cameras");
            return new SceneDef(id, size, places, cameras);
        }
    }
}
