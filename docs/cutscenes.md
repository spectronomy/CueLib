# Scripted cutscenes

A JSON cutscene tells CueLib which shot or action comes next. You can iterate on the file in a datapack and reload it without recompiling your mod. Build the set and name its cameras first. If you can switch between those angles with commands, the same names will work in the script.

## Write a first cutscene

Put the example below in `data/mymod/cuelib/cutscene/first_shot.json` inside an enabled datapack or under your mod's resources. It uses CueLib's built-in campfire, so you can test it before exporting your own set. Run `/reload` after changing the datapack, then `/cuelib play mymod:first_shot @s` in-game.

```json
{
  "scene": "cuelib:example_campfire",
  "look": {"self": true, "chat": false, "bars": true},
  "time": "sunset",
  "end": "close",
  "steps": [
    {"camera": "wide"},
    {"subtitle": "The fire was still warm.", "ticks": 80, "wait": 30},
    {"path": ["wide", "side", "main"], "ticks": 160, "look_at": "place:1"},
    {"sound": "minecraft:block.note_block.chime", "pitch": 0.8},
    {"act": "wave", "place": "2", "wait": 60},
    {"act": "none", "place": "2"},
    {"fade": 1, "ticks": 20}
  ]
}
```

The title stays visible for 80 ticks. The path starts after 30 of those, so the subtitle is still visible during the first part of the move. The path itself takes 160 ticks, close to eight seconds at 20 ticks per second. Players return afterward because `end` is `close`. Set it to `stay` when the last shot should become a lobby and let players leave later.

## How the timeline works

Each object in `steps` has one action. If you want music to start while the view fades in, use two objects. The music step advances immediately by default, so the fade starts alongside it.

`ticks` describes the length of an effect or movement when that step supports it. `wait` controls when the next step starts. A camera transition or path waits for its own duration by default. A subtitle or sound starts and advances immediately unless you add a wait. A standalone `{"wait": 40}` holds the current scene state for about two seconds. `"wait": 0` on a path or fade lets editing of the timeline continue while it plays. If a following step changes the same camera, it can replace the movement before it finishes.

Use datapacks you trust. A cutscene can run server commands. The server form runs once at the scene origin. The player form runs from each viewer, `skippable` defaults to `true`, and `end` defaults to `close`. Optional `look`, `time`, and `weather` run at the beginning. `scene` is the structure ID needed when CueLib must open the set for you.

## Shots, sound, and timing

| Step | Example | What to expect |
| --- | --- | --- |
| `camera` | `{"camera":"main","transition":"fade","ticks":30}` | Moves to a named camera. Accepts `cut` (default), `blend` (40 ticks by default), or `fade` (30). `ticks` controls the transition. |
| `path` | `{"path":["wide","side","main"],"ticks":160,"ease":"smooth"}` | Takes a curve through two or more cameras. Defaults to 100 ticks and smooth easing. `transition` applies on entry and uses its default length. `there_and_back` repeats forward and back, and the step waits for one round trip by default. |
| `wait` | `{"wait":40}` | Keeps the current state before advancing. |
| `subtitle` | `{"subtitle":{"text":"Back at camp.","italic":true},"ticks":80}` | Shows a string or a Minecraft text component. Defaults to 60 ticks. Vanilla clients get an action-bar message. |
| `sound` | `{"sound":"minecraft:block.note_block.chime","volume":0.8,"pitch":1}` | Plays a one-off sound for the viewers. Volume and pitch default to 1. |
| `music` | `{"music":"minecraft:music.overworld.cherry_grove","volume":0.6}` | Sets music for the scene, including late joiners. Use `{"music":null}` to fade it out. |
| `fade` | `{"fade":1,"ticks":20}` | Fades the picture toward black at `1` or clears it at `0`. The active shot keeps moving. Defaults to 20 ticks. |

For a camera or path, `look_at` takes a name like `"place:1"` or a point such as `[2.5, 1.5, 4.5]` relative to the scene origin. CueLib picks the current occupant or mannequin at the start of the step and falls back to the place if it's empty. `follow` needs a place with an entity to follow. It treats the camera poses as offsets from that entity, so set up those offsets deliberately. Add `"shake": 0.4` for a little hand-held movement. Path easing accepts `linear`, `smooth`, `in`, and `out`. See [Camera and shots](camera.md) for what they look like.

## Change the set and the cast

| Step | Example | What to expect |
| --- | --- | --- |
| `act` | `{"act":"wave","place":"2","hold":"minecraft:cake"}` | Applies `wave`, `lie`, or `none` to the named place. Omit `place` to affect every place. `hold` gives the occupant a visual prop. |
| `mannequin` | `{"mannequin":"Notch","place":"3"}` | Sets the stand-in for an empty place. Set `mannequin` to `null` to remove it. |
| `look` | `{"look":"film"}` | Picks `film` or `scene`, or takes an object with `self`, `chat`, and `bars`. In the object form, omitted flags are false. |
| `time` | `{"time":"sunset"}` | Sets the visible time. Accepts day-time ticks or `day`, `noon`, `sunset`, `night`, `midnight`, `sunrise`, and `world`. |
| `weather` | `{"weather":"rain"}` | Sets visual weather with `clear`, `rain`, `snow`, or `thunder`. Use `world` to go back to the world's weather. |
| `command` | `{"command":"tellraw @s {\"text\":\"Welcome back.\"}","as":"players"}` | Runs a server command from the scene. The default `server` runs once. `players` runs it once per viewer, making `@s` the current player and using game-master permissions. Commands still execute when skipped. |

A skippable cutscene ends early when all viewers who can vote have held Jump. The remaining steps run without their waits. CueLib skips one-off sounds and subtitles, and applies final state such as camera positions and music. Use cutscene commands for changes the game still needs when a viewer skips. The scene closes or stays according to `end`.

## Run it from your mod

Use `Cue.play(server, cutsceneId, players)` when you have a group and want CueLib to open the `scene` named in the file. Check the set has enough free places for the group. Call `scene.play(cutsceneId)` when people are already in the scene. The file's `scene` field is ignored in that case, and the new cutscene replaces the one already playing.

CueLib reads the file again each time you play it and validates marker references before any steps run. If it reports a step number, compare the camera and place names with `/cuelib check <scene>`. If it cannot find the file, check that you have enabled the pack, run `/reload`, and matched the namespaced ID to `data/<namespace>/cuelib/cutscene/<path>.json`.
