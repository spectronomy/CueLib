package dev.spectronomy.cuelib.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import org.jetbrains.annotations.Nullable;

/**
 * a scene's or a cutscene's own music. it fades in and out over two seconds, plays on the music slider, and while it
 * plays the game's music stays quiet (MusicManagerMixin). render thread only
 */
public final class FilmMusic {
    private static final float STEP = 1 / 40f;
    private static @Nullable Track current;
    private static long started;

    /** this track (null: none, the game's music comes back). the same track again just carries on */
    public static void play(@Nullable SoundEvent sound, float volume) {
        Minecraft mc = Minecraft.getInstance();
        if (current != null && sound != null && current.getLocation().equals(sound.getLocation()) && !current.isStopped()) {
            current.max = volume;
            current.target = 1;
            return;
        }
        if (current != null) current.target = 0; // fades out on its own and stops
        current = null;
        if (sound == null) return;
        mc.getMusicManager().stopPlaying(); // ours instead
        current = new Track(sound, Math.max(0, volume));
        started = net.minecraft.Util.getMillis();
        mc.getSoundManager().play(current);
    }

    /** ours is on, so the game's music waits */
    public static boolean playing() {
        if (current == null || current.isStopped()) return false;
        // a sound takes a moment to start; one that never does (a missing sound) mustn't keep the game quiet forever
        return Minecraft.getInstance().getSoundManager().isActive(current) || net.minecraft.Util.getMillis() - started < 1000;
    }

    /** logged out: no fade, it's just gone */
    public static void reset() {
        if (current != null) Minecraft.getInstance().getSoundManager().stop(current);
        current = null;
    }

    private static final class Track extends AbstractTickableSoundInstance {
        float max, level, target = 1;

        Track(SoundEvent sound, float max) {
            super(sound, SoundSource.MUSIC, SoundInstance.createUnseededRandom());
            this.max = max;
            relative = true;
            attenuation = Attenuation.NONE;
            volume = 0.001f; // the sound engine skips a sound that starts at 0
        }

        @Override
        public void tick() {
            level = level < target ? Math.min(target, level + STEP) : Math.max(target, level - STEP);
            volume = Math.max(0.001f, level * max);
            if (target == 0 && level == 0) stop();
        }
    }

    private FilmMusic() {}
}
