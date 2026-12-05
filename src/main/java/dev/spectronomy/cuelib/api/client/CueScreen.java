package dev.spectronomy.cuelib.api.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * a screen over the live scene: no blur, no dark background, and the game keeps running behind it (even in single
 * player), so the camera keeps moving and players keep waving. extend it for a lobby menu:
 *
 * <pre>{@code
 * public class LobbyScreen extends CueScreen {
 *     public LobbyScreen() { super(Component.literal("lobby")); }
 *
 *     @Override protected void init() {
 *         addRenderableWidget(Button.builder(Component.literal("ready"), b -> ...).bounds(width / 2 - 50, height - 40, 100, 20).build());
 *     }
 * }
 * }</pre>
 *
 * esc still closes it, override shouldCloseOnEsc if a lobby shouldn't let go.
 */
public abstract class CueScreen extends Screen {
    protected CueScreen(Component title) { super(title); }

    /** nothing: the scene is the background (on 1.20 a screen calls this from its own render) */
    @Override
    //? if >=1.21 {
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {}
    //?} else
    /*public void renderBackground(GuiGraphics g) {}*/

    @Override
    public boolean isPauseScreen() { return false; }
}
