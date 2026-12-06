# Java API

Use the server API when you need real players to join a scene. Use the client API when you only need one local camera or a screen over a scene. The supported packages are `dev.spectronomy.cuelib.api` and `dev.spectronomy.cuelib.api.client`, excluding members marked internal.

## Add CueLib to a mod

Pick a build for the Minecraft version and loader you're building against. Once that file is available on Modrinth, use the matching version in your dependency. Replace the example version with the one from the file's version page.

```kotlin
repositories {
    maven("https://api.modrinth.com/maven")
}

dependencies {
    implementation("maven.modrinth:cuelib:<version>")
}
```

The dependency configuration can vary with your modding toolchain. With Fabric Loom, use the mod dependency configuration appropriate for your mappings and Minecraft version. Declare `cuelib` as a dependency in your loader metadata if your mod requires it at runtime, and keep client classes out of code loaded on a dedicated server.

The Java examples use Mojang names. Recent versions create resource IDs with `ResourceLocation.fromNamespaceAndPath("mymod", "campfire")`. On 1.20.1, use `new ResourceLocation("mymod", "campfire")`. Minecraft 1.21.11 and later use `Identifier.fromNamespaceAndPath` with Mojang names. Use the types and names from your target's mappings.

## Open, find and close scenes

Run scene operations on the server thread. This example starts a camera for a player who joins successfully. In a listener or packet handler, catch `CueException` for a missing or invalid scene and report its message.

```java
CueScene scene = Cue.open(server, campfireId);
if (scene.join(player, "1")) {
    scene.camera("main", Transition.fade(30));
}
```

| API | When to use it |
| --- | --- |
| `Cue.load(server, id)` | Inspect a validated structure as a `SceneDef` before opening a scene. |
| `Cue.open(server, id)` | Open a structure on the stage. Calling it again for an already open ID gives you the existing scene. |
| `Cue.openAt(level, origin, def)` | Register a set in the existing world. Use `SceneDef.builder(id)` and relative positions. |
| `Cue.reload(server, id)` | Reread a structure. Use the replacement handle if the scene was open, or expect `null` if it was closed. |
| `Cue.find(id)`, `Cue.sceneOf(player)`, `Cue.all()` | Find a scene, check where a player is, or inspect active scenes without opening another one. |
| `Cue.STAGE` | Dimension key for the void stage used by exported sets. |
| `scene.join(player)`, `scene.join(player, name)` | Take a free place or request one by name. An explicit join can move a player already there. Check the boolean before starting a menu or counting them as present. |
| `scene.leave(player)`, `scene.close()` | Return one person or everyone. A close begins an animated return. Use `onClosed` for completion. |
| `scene.players()`, `scene.placeOf(player)`, `scene.freePlaces()` | Inspect the live roster and seat assignments. `placeOf` can be `null`. |
| `scene.id()`, `scene.def()`, `scene.level()`, `scene.origin()`, `scene.isOpen()` | Identify a scene and its location. `isOpen()` goes false when closing begins. |
| `scene.cameraPose(name)`, `scene.placePos(name)` | Get a named camera pose or place position in world coordinates. Use `def()` for the definition's relative positions. |

`SceneDef.Builder` supports `seat` and `spot` for ordinary places, `place` for a `SceneDef.Place` that includes an act or mannequin, `camera` for named lens positions, and `size` for recording bounds. `build()` requires at least one camera. See the [example for an existing world location](scenes.md#use-a-location-in-the-existing-world).

## Change a scene from code

- `camera` and `show` take either a named angle or a `Shot`. Supply a player to set an individual view. `showShared` releases it, and `shot` reads the active shot. `look` and `fade` control presentation. See [Camera and shots](camera.md).
- `act(player, act)` overrides an occupant's act. `act(place, act)` changes the default for that place. `mannequin(place, skin)` fills a free place. See [Scenes and markers](scenes.md#make-the-set-feel-occupied).
- `time`, `weather`, and `music` set and read scene state. Use `-1` for world time, `null` for world weather, or `null` for music to release the override.
- `Cue.play(server, id, players)` opens the cutscene's set and starts playback. `scene.play(id)` starts playback in an already open scene. `scene.cutscene()` is the active script ID or `null`. See [Scripted cutscenes](cutscenes.md).

## Listen for lifecycle changes

Register `CueEvents` listeners once during mod setup. They all run on the server thread. Filter by scene ID if you only handle a particular lobby or sequence.

| Listener | What it tells you |
| --- | --- |
| `onOpened(scene -> …)` | The scene opened and is available for use. |
| `onJoined((scene, player) -> …)` | A player joined a place. |
| `onLeft((scene, player) -> …)` | A player finished leaving, disconnected, or was taken out of the scene. |
| `onClosed(scene -> …)` | The scene was removed after its occupants returned or logged out. |
| `onCutsceneEnded((scene, cutsceneId) -> …)` | A cutscene ended, which also happens when it is skipped, replaced, or its scene closes. Treat this as a signal to release state. |

For local camera work, see [the client API examples](camera.md#drive-the-camera-on-one-client). To make your own client screen, start with [Lobbies and menus](lobby.md#put-the-ready-button-on-top).
