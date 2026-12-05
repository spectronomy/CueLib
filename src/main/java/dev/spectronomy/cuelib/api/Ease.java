package dev.spectronomy.cuelib.api;

/** how a move speeds up and slows down. SMOOTH is the one you almost always want. */
public enum Ease {
    LINEAR, SMOOTH, IN, OUT;

    public float apply(float t) {
        t = Math.max(0, Math.min(1, t));
        return switch (this) {
            case LINEAR -> t;
            case SMOOTH -> (float) (0.5 - 0.5 * Math.cos(Math.PI * t));
            case IN -> t * t;
            case OUT -> 1 - (1 - t) * (1 - t);
        };
    }
}
