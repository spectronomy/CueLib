# CueLib

Live scenes for Minecraft mods. Build a set in the game, mark where players sit and where the cameras are, and
CueLib puts the real players into the shot, with their own skins and names. Lobbies, waiting rooms and cutscenes
get built the same way.

By spectronomy. Forge 1.20.1, NeoForge 1.21.1, 1.21.11 and 26.1.2 to 26.3, and Fabric from 1.20.1 to 26.3.

**[Read the CueLib Wiki](docs/README.md)** for an in-game walkthrough, scripts, commands and the Java API.

## What it does

- **Scenes from structures.** A scene is an ordinary structure file (`.nbt`). It gets built once, on its own spot
  in an empty dimension (`cuelib:stage`), so it never touches anyone's survival world.
- **Markers instead of coordinates.** Armor stands named `seat:1`, `spot:host` or `camera:main` mark the places
  and cameras. Their rotation sets the facing, and the head tilt sets the pitch. They're removed when the scene is
  built.
- **Real players in the picture.** Players on a `seat` sit, and on a `spot` they stand. Everyone in the scene sees
  the same shot, themselves included, with their name over their head. Players can join at any time and get the
  current shot right away.
- **Camera.** A shot can hold still, move between two cameras, or follow a smooth path through any number of them.
  It can keep someone in frame (`lookingAt`) or ride along with them (`following`). Transitions can cut, blend or
  fade through black. Each camera can set its own field of view and roll, and a shot can shake a little, like a
  hand-held camera. While the cue camera is on, the HUD, hand and block outline are hidden, and toasts wait until
  it's over. The player can't move or click, but the chat still works.
- **A shot for each player.** Everyone can share one shot, or one player can get a close-up of their own seat while
  the others keep the wide one.
- **Cutscenes as data.** A JSON file in a datapack lists the steps: cameras, paths, waits, subtitles, sounds,
  music, poses, time, weather and commands. Players can hold jump to skip it, once everyone in the scene wants to.
- **A lived-in set.** People in the scene can wave, lie down or hold an item. Each scene has its own time of day,
  weather and music. An empty seat can hold a mannequin with any player's skin, so a lobby with one player doesn't look dead.
- **Menus over the scene.** `CueScreen` is a screen with no blur and no pause, so a lobby menu sits over the live
  scene.
- **Author tools.** `/cuelib preview <camera>` looks through a camera marker before anything is exported.
  `/cuelib reload <scene>` rebuilds an open scene from a fresh export, and everyone in it stays at their place.
- **Safe to leave.** Leaving fades out, takes the player back to where they were, and waits for the world to load
  before fading in. Players can't be hurt while they're in a scene, and they can't break, place, open or use anything in it either (vanilla clients included), so a lobby can't get wrecked. If the server crashes, they're back in place at
  their next login.
- **Vanilla friends.** Players without the mod can still join. They sit in the scene and see the mannequins, but
  they don't get the camera, poses, time or weather. Subtitles go to their action bar instead.

More in the wiki: [scenes and markers](docs/scenes.md), [camera](docs/camera.md), [cutscenes](docs/cutscenes.md),
[lobbies](docs/lobby.md), [commands](docs/commands.md).

## Making a scene

1. Build the set somewhere in a creative world.
2. Stand where a player should sit (on top of the block they sit on), look the way they should face, and run
   `/cuelib marker seat 1`. Use `spot` for standing places. For a camera, stand where the lens should be and look
   through it: `/cuelib marker camera main`.
3. Save the set together with its markers: `/cuelib export mymod:campfire <from> <to>`. Any size works. A structure
   block works too, with "Include entities" turned on.
4. Try it: `/cuelib join mymod:campfire`, `/cuelib camera mymod:campfire main fade`, `/cuelib leave`.
5. To ship the scene, copy `<world>/generated/mymod/structures/campfire.nbt` to
   `src/main/resources/data/mymod/structure/campfire.nbt` in your mod (`structures/` on Minecraft 1.20.1).

`/cuelib check <scene>` lists what CueLib sees in a scene, or says exactly what's wrong with it.

Marker names can carry settings: `camera:close fov=40 roll=5`, or `seat:2 pitch=20` to make the player look down.
Places are handed out in name order, counted the way people count (`2` comes before `10`). A camera named `main`
is the one a scene opens with.

CueLib ships an example to copy from: `cuelib:example_campfire`, with three seats (Notch's mannequin sits on the
third), a standing spot and the cameras `main`, `wide` and `side`. `/cuelib play cuelib:example_intro @p` plays the
example cutscene in it.

## Using it from code (server)

```java
CueScene scene = Cue.open(server, ResourceLocation.fromNamespaceAndPath("mymod", "campfire"));
scene.join(player);                          // first free place
scene.join(host, "1");                       // or a given one
scene.camera("wide", Transition.blend(60));
scene.show(Shot.move(scene.cameraPose("main"), scene.cameraPose("wide"), 400, Ease.SMOOTH).thereAndBack(),
        Transition.fade(30));                // a slow drift, back and forth
scene.camera(host, "close", Transition.CUT); // a shot just for the host
scene.act(host, Act.wave());
scene.time(13000);
scene.weather(Weather.RAIN);
scene.mannequin("4", "Notch");               // an empty seat that doesn't look empty
scene.play(ResourceLocation.fromNamespaceAndPath("mymod", "intro")); // data/mymod/cuelib/cutscene/intro.json
```

See the [API guide](docs/api.md#add-cuelib-to-a-mod) for the name and constructor of resource IDs on your Minecraft version.

For a place that's already in the world (a village, a boss arena), build the scene in code and open it there:

```java
SceneDef def = SceneDef.builder(id)
        .spot("hero", new Vec3(0.5, 0, 0.5), 180, 0)
        .camera("main", CamPose.of(new Vec3(0.5, 2, 6), 180, 10))
        .build();
CueScene s = Cue.openAt(level, arenaCenter, def);
```

## Using it from code (client only)

A cutscene that needs no server can drive the camera directly:

```java
CueCamera.play(Shot.move(a, b, 100, Ease.SMOOTH), Transition.fade(30), CueLook.FILM);
CueCamera.subtitle(Component.literal("somewhere far away"), 80);
CueCamera.stop(Transition.blend(40));        // glides back into the player's eyes
```

A lobby menu over a live scene extends `CueScreen` (see [lobbies](docs/lobby.md)).

## Depending on it

```kotlin
repositories { maven("https://api.modrinth.com/maven") }
dependencies { implementation("maven.modrinth:cuelib:<version>") }
```

Pick the file for your loader and Minecraft version. On Fabric, CueLib needs Fabric API.

Only `dev.spectronomy.cuelib.api` and `api.client` are the API. Everything else can change between versions.
