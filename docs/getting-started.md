# Getting started

Start with the included campfire. Once you've seen how it looks, build a small set of your own. Two camera angles and one seat are enough to learn the whole workflow.

## What to install

Use the CueLib build that matches both your Minecraft version and your loader. For Fabric, install Fabric API alongside it. See [CueLib on Modrinth](https://modrinth.com/project/cuelib) for releases when available. Put the matching jar in the instance's `mods` folder. On a dedicated server, install CueLib on the server to run scene commands and on clients that should see the cinematic camera and visual effects.

The examples here run in creative single-player with cheats on, or on a server where you have permission to use operator commands. Run the first tests as a player in-game. `@s` in these examples means you.

## Build the example from source

You can also build a jar while the download page is still waiting for its first release. Clone the [CueLib repository](https://github.com/spectronomy/CueLib), then run the Gradle wrapper from its root. The build uses a Java 25 Gradle daemon and the Java toolchain for the Minecraft target.

For Minecraft 1.21.1 on Fabric, use:

```powershell
.\gradlew.bat :1.21.1-fabric:build
```

On Linux or macOS, use `./gradlew :1.21.1-fabric:build`. Find the game jar in `versions/1.21.1-fabric/build/libs/`, then copy it into a matching Fabric instance with Fabric API. The `-sources.jar` is for reading code. For a different loader or Minecraft version, pick the matching project in the repository's [versions folder](../versions).


## Play the campfire demo

```mcfunction
/cuelib play cuelib:example_intro @s
```

You should see a flyover of the built-in campfire set. The demo has three named seats, a standing spot and three camera markers (`main`, `wide` and `side`). It ends on the set so you can keep trying things. On a client with CueLib, holding Jump votes to skip a skippable cutscene.

```mcfunction
/cuelib camera cuelib:example_campfire side blend 40
/cuelib leave
```

The first line gives you a different angle. `40` is about two seconds at 20 ticks per second. The second line returns you to where you stood before joining. Use `/cuelib close cuelib:example_campfire` to close the scene for everyone on it.

## Make your own scene

Build a compact set you can see from a couple of angles. Include enough room around it for the camera, since you'll want the exported box to contain both the set and all the markers.

1. Stand on the block where someone should sit, face the fire and place a seat with `/cuelib marker seat 1`. For a standing position, stand where the player's feet should go and use `/cuelib marker spot host`.
2. Walk to a spot with a clear view of the set. Aim the way you want the camera to look and run `/cuelib marker camera main`. Move to a second angle and run `/cuelib marker camera side fov=50`. The camera lens sits at the marker's eye height.
3. Look through that second camera with `/cuelib preview side`. Use `/cuelib preview stop` to go back to your eyes. If you're looking at the back of a chair, adjust the marker here, while you can still walk around freely.
4. Pick two opposite corners that enclose the blocks and all the markers. Run `/cuelib export mymod:campfire <from> <to>`, replacing each placeholder with three coordinates. For a set inside the box from `(10, 64, 10)` to `(24, 73, 24)`, the full command is `/cuelib export mymod:campfire 10 64 10 24 73 24`.
5. Check what CueLib read, join, and try the other angle.

```mcfunction
/cuelib check mymod:campfire
/cuelib join mymod:campfire @s
/cuelib camera mymod:campfire side fade 30
/cuelib leave
```

`/cuelib check` should list `1` under places and `main` and `side` under cameras. If a marker is missing, check its position against the export box. If you exported through a structure block, turn on **Include entities** before saving.

## Use the scene in another world

The export lives at `<world>/generated/mymod/structures/campfire.nbt`. To bundle it with a mod or datapack, copy it into `data/mymod/structure/campfire.nbt` under its resources. Minecraft 1.20.1 uses `structures/` in that resource path. Keep the `mymod` namespace and `campfire` path consistent when you refer to the ID `mymod:campfire`.

Once the file works, try a [JSON cutscene](cutscenes.md#write-a-first-cutscene) to put your shots in order. If you're making a queue or a team lobby, go to [Lobbies and menus](lobby.md).
