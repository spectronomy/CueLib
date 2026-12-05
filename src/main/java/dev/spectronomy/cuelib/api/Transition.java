package dev.spectronomy.cuelib.api;

/**
 * how the picture gets from one shot to the next. CUT jumps, BLEND glides the camera over, FADE goes through black
 * and switches at the darkest moment.
 */
public record Transition(Kind kind, int ticks, Ease ease) {
    public enum Kind { CUT, BLEND, FADE }

    public static final Transition CUT = new Transition(Kind.CUT, 0, Ease.LINEAR);

    public static Transition blend(int ticks) { return new Transition(Kind.BLEND, Math.max(1, ticks), Ease.SMOOTH); }

    public static Transition fade(int ticks) { return new Transition(Kind.FADE, Math.max(2, ticks), Ease.SMOOTH); }
}
