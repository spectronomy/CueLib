package dev.spectronomy.cuelib.api;

/** something is wrong with a scene (missing structure, broken marker...). the message is written for the scene's author. */
public class CueException extends Exception {
    public CueException(String message) { super(message); }
}
