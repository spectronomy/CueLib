# Scenes and markers

You build the set in a normal world and export it as a Minecraft structure. CueLib reads the marked seats and cameras from the export, removes those markers, and builds the set in its own space in the `cuelib:stage` dimension. The people you see on the set are the players who've joined the scene, with their own skins and names.

Use [Getting started](getting-started.md#make-your-own-scene) for a complete first build. This page explains the choices you'll make once that first set is working.

## Place seats, standing spots, and cameras

| Marker name | Where to put it | What you get |
| --- | --- | --- |
| `seat:1` | On top of the block the player should sit on | One player, with a sitting pose |
| `spot:host` | Where the standing player's feet should be | One standing player |
| `camera:main` | Where you'd stand to frame the shot | The lens at marker eye height |

`/cuelib marker seat 1` creates the first marker. Use `spot` or `camera` in the same position in the command for the other types. Your facing becomes the marker's yaw and your up or down look becomes its pitch. You can also name an armor stand yourself and use the stand's rotation and head tilt.

Places share one set of names, so `seat:host` and `spot:host` collide. Names accept letters, digits, underscores, dots, and hyphens. When a player joins without picking a place, the first free one is chosen in natural name order, so `2` goes before `10`. Name the opening camera `main`. If there's no `main`, the first camera by name is used.

### Tune a marker

Put the settings after the name, separated by spaces. For example, `/cuelib marker camera close fov=40 pitch=12` puts a tighter lens on the cast and points it slightly down. An armor stand with the same setup would be named `camera:close fov=40 pitch=12`.

| Setting | Markers | What changes |
| --- | --- | --- |
| `pitch=12` | All | Overrides head tilt in degrees. Positive looks down. |
| `fov=40` | Camera | Narrows the view. Accepts 1 through 170 degrees. If omitted, the client's FOV is used. |
| `roll=5` | Camera | Tilts the picture. |
| `act=wave` | Seat or spot | Starts the occupant waving. Also accepts `lie` and `none`. |
| `hold=minecraft:cake` | Seat or spot | Gives the occupant a visual prop in their main hand. |
| `skin=Notch` | Seat or spot | Fills an empty place with a mannequin using that player's skin. |

The marker has to be inside your export box, even if it stands outside the set itself. If a camera, place, or setting is invalid, `/cuelib check mymod:campfire` is the fastest way to find it.

## Make the set feel occupied

You can set an act on a place and let anyone who takes it inherit it. A personal act takes priority. For example, let whoever sits at `1` hold a cake and have the host wave for a moment.

```java
scene.act("1", Act.NONE.holding(cakeId));
scene.act(host, Act.wave());
scene.act(host, null); // Resume the act set on the host's place.
```

Use `Act.NONE` to suppress the place's act for that player. `Act.lie()` lies them down where the place is. The held item is visual. The API takes a Minecraft item ID and leaves the player's inventory alone.

Mannequins disappear when the place is occupied and return when it's free. They're sent to clients without creating a persistent server entity. Vanilla clients can see the stand-ins. `scene.mannequin("1", null)` removes the mannequin. If a skin lookup fails, CueLib uses a default skin and logs it.

## Set the time, weather, and music

```java
scene.time(13000);
scene.weather(Weather.RAIN);
scene.music(trackId, 0.6f);
```

Time and weather affect how the scene renders for clients with CueLib. Use day-time ticks or `-1` to restore the world's own time. Pick `CLEAR`, `RAIN`, `SNOW`, or `THUNDER`, or pass `null` to restore the world's weather. Scene weather doesn't create lightning, wet blocks, or snow layers.

Music uses the player's music volume. It fades in and out, starts for people who join late, and stops for those who leave. A sound from the base game or your mod can be used as the track. `scene.music(null, 0)` fades it out and hands the music back to Minecraft.

## Edit a set that's already open

Re-export under the same ID and run `/cuelib reload mymod:campfire`. CueLib reads the new file before replacing the live set. If validation fails, the current set stays usable. If it succeeds, the new structure goes in a fresh slot and CueLib moves occupants to their corresponding places when possible. A running cutscene ends, and scene time, weather, and acts set from code carry over. Java callers should use the new handle returned from `Cue.reload`.

A world export under `<world>/generated/<namespace>/structures/` takes priority over a bundled structure with the same ID. If you updated the bundled file but see an older set, check the world's generated folder.

## Use a location in the existing world

For a village, arena, or other set you already have, open the scene directly there. The positions in the definition are offsets from the origin you pass to `Cue.openAt`. A coded camera's position is the lens itself, with no marker eye-height adjustment.

```java
SceneDef definition = SceneDef.builder(arenaId)
        .spot("hero", new Vec3(0.5, 0, 0.5), 180, 0)
        .camera("main", CamPose.of(new Vec3(0.5, 2, 6), 180, 10))
        .build();
CueScene scene = Cue.openAt(level, arenaCorner, definition);
```

`Cue.openAt` registers that location for a scene. It leaves the world's blocks where they are. Add seats, cameras, and props exactly where you want them when defining the scene, and keep Minecraft's chunk loading in mind for shots that travel far.
