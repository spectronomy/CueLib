# Lobbies and menus

A CueLib lobby is a live scene with a menu in front of it. The scene handles seats, cameras, and returning players to the world. Your mod handles who's ready, what the buttons do, and when the next part of the game starts.

## Get the scene working before adding the menu

Build a set with one place for each person you want in the lobby. If you have four players, export four seats or spots. Give the default angle a name like `main`. Put another camera at `side` so you can test how the view changes. Consider adding a mannequin to an empty seat so a lobby with only one player still looks occupied.

On the server thread, open the scene and check what `join` returns before opening the menu. A join can fail if the places are full or the scene is closing.

```java
CueScene lobby = Cue.open(server, lobbyId);
if (!lobby.join(player)) {
    player.sendSystemMessage(Component.literal("The lobby is full or closing."));
    return;
}

// Send your own packet to this player to show the lobby menu.
```

Set a specific place with `lobby.join(player, "host")` if you made a distinct host spot. Use `lobby.placeOf(player)` to look up their current seat. A personal camera stays active until you call `showShared` again.

```java
Shot drift = Shot.move(lobby.cameraPose("main"), lobby.cameraPose("side"),
        320, Ease.SMOOTH).thereAndBack();
lobby.show(drift, Transition.fade(30));
```

The same shared drift is already under way when the second player joins. Use `CueLook.SCENE` when the cast should see themselves and still read chat. See [Camera and shots](camera.md) for private angles and presentation controls.

## Put the Ready button on top

`CueScreen` is a Minecraft screen with a transparent background. Its default behavior keeps the game running in single-player, which lets the scene keep moving. Build the screen on the client and open it when your mod receives its lobby packet. As an example, here is the screen on Minecraft 1.21.1. Use the GUI classes and method signatures for the Minecraft version your mod targets.

```java
public final class LobbyScreen extends CueScreen {
    private final Runnable sendReady;

    public LobbyScreen(Runnable sendReady) {
        super(Component.literal("Campfire lobby"));
        this.sendReady = sendReady;
    }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(Component.literal("Ready"), button -> sendReady.run())
                .bounds(width / 2 - 50, height - 40, 100, 20)
                .build());
    }
}
```

When you construct the screen, give it a callback that sends your Ready message to the server. Update the count from server state. Keep membership checks on the server, because someone can leave the scene while their screen is still open. Esc closes the screen by default. If you override `shouldCloseOnEsc()`, give players a visible way to leave or close it.

## Close the lobby and return players

`lobby.leave(player)` returns one player to their original location. `lobby.close()` starts returning everyone. Register `CueEvents.onClosed` once during mod setup if you need to run an action after the scene has finished closing. Filter by the right scene ID, since the listener fires for every CueLib scene on the server.

```java
CueEvents.onLeft((scene, player) -> {
    if (scene.id().equals(lobbyId)) {
        // Remove readiness and tell the client to close its lobby screen.
    }
});
```

`onJoined` and `onLeft` are good places to refresh the roster. A disconnect can also trigger a leave, so clear the player's server-side state even if the client is no longer around to receive a packet. Keep the menu tied to membership in your lobby. A camera may remain active for another feature after this lobby ends.
