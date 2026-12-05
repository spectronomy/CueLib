package dev.spectronomy.cuelib.api;

/**
 * how the screen looks while a cue camera is on. the hud, hand and block outline are always gone, and the player
 * can't move or click.
 *
 * @param self the player sees their own body in the shot, with their name over it
 * @param chat chat messages still pop up
 * @param bars black cinema bars at the top and bottom
 */
public record CueLook(boolean self, boolean chat, boolean bars) {
    /** lobbies and waiting rooms: you, your friends and the chat */
    public static final CueLook SCENE = new CueLook(true, true, false);
    /** cutscenes: bars, no chat, and the real player stays out of the picture */
    public static final CueLook FILM = new CueLook(false, false, true);
}
