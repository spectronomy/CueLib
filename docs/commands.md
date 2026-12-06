# Command reference

All commands begin with `/cuelib` and require operator permission level 2. Run them in-game while building. Where the syntax accepts `[players]` you can use a player name or a selector such as `@s` or `@a[distance=..10]`. If a target is optional and you omit it, the command uses the player who ran it. Provide targets when running from the server console.

Angles in `<like this>` are required arguments and square brackets indicate optional arguments. Replace the whole placeholder with its value.

## Build and inspect

| Command after `/cuelib` | How to use it |
| --- | --- |
| `marker <seat\|spot\|camera> <name> [settings]` | Stand where the marker should go and aim first. Try `marker camera side fov=50`. See the [marker settings](scenes.md#tune-a-marker). |
| `preview <camera>` | View the nearest matching marker within the search area around you, before exporting. You need CueLib on the client and must be outside an active scene. In a scene, use `view` instead. |
| `preview stop` | Return from the preview to your eyes. |
| `export <scene> <from> <to>` | Save the set and its entities. Use a scene ID and two triples of block coordinates that include every marker. |
| `check <scene>` | Read the exported or bundled structure and list its size, places, and cameras. Start here if a camera name doesn't resolve. |
| `reload <scene>` | Read the structure again. If it's open, CueLib replaces the live copy when the new one validates. This command is for structures. Use Minecraft's `/reload` to pick up changed datapack JSON. |

## Put someone in the shot

| Command after `/cuelib` | How to use it |
| --- | --- |
| `open <scene>` | Prepare an empty scene. Use `join` to actually put people in it. |
| `join <scene> [players] [place]` | Open the scene if needed, then seat the target players. To choose a named place, supply a target before it, as in `join mymod:campfire @s 1`. Each place fits one player. |
| `leave [players]` | Return specific players to where they were. Try `leave` to move yourself back. |
| `close <scene>` | Return everyone and close the scene. Use this at the end of a shared session. |
| `list` | See which scenes are open or closing and who is in them. |
| `play <cutscene> [players]` | Run a JSON cutscene. If the file names a scene, CueLib opens it and brings the targets in. Without a scene in the file, the command plays it in the already-open scenes that contain those targets, with the people already there. |

## Change a live scene

The last argument for `camera` and `view` can be `cut`, `blend [ticks]`, or `fade [ticks]`. Omitting it cuts immediately. With no duration, blend uses 40 ticks and fade uses 30.

| Command after `/cuelib` | How to use it |
| --- | --- |
| `camera <scene> <camera> [transition]` | Set the shared camera, for example `camera mymod:campfire side blend 40`. |
| `view <players> <camera> [transition]` | Give the targets their own angle. The camera name is looked up in each player's scene. |
| `view <players> shared [transition]` | Restore the shared angle for those targets. |
| `act <players> <none\|wave\|lie\|reset> [item]` | Apply a personal act. Use `reset` to inherit the place's behavior again. `none` explicitly makes the player just sit or stand. |
| `act place <scene> <place> <none\|wave\|lie> [item]` | Set the act and optional item for the place itself. It also applies when that space is occupied by a mannequin. |
| `mannequin <scene> <place> <skin>` | Use a Minecraft player name to fill an empty place. Use `remove` in the skin argument to clear it. |
| `time <scene> <time>` | Use ticks or `day`, `noon`, `sunset`, `night`, `midnight`, `sunrise`, or `world`. |
| `weather <scene> <weather>` | Choose `clear`, `rain`, `snow`, `thunder`, or `world`. The effect is visual for people in the scene. |
| `music <scene> <sound> [volume]` | Use a sound ID. Volume defaults to 1 and this command accepts 0 through 4. Use `music <scene> stop` to fade back to the game's music. |

If you're still unsure which command fits, try the [walkthrough](getting-started.md). It goes from the built-in demo to a set you export yourself.
