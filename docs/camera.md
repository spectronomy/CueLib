# Camera and shots

Start with two named cameras. Give `main` to the wide angle and `side` to a tighter one. When you need the picture to change, decide whether to switch between those angles or move a camera along a route. CueLib gives you a different tool for each.

## Switch between angles

```mcfunction
/cuelib camera mymod:campfire side cut
/cuelib camera mymod:campfire main blend 40
```

`cut` switches immediately. `blend` moves the camera from the view you see now to the next one. Use `fade` when those points are far apart or a blend would pass through a wall. It goes to black, switches angles, then reveals the new view. `fade 30` is roughly one and a half seconds for the whole transition at a steady 20 ticks per second.

The API equivalents are `Transition.CUT`, `Transition.blend(40)`, and `Transition.fade(30)`. The factories use smooth easing. Use `new Transition(kind, ticks, ease)` when you need a specific easing curve.

## Move the lens along a route

A `CamPose` has the position of the lens, yaw and pitch, roll, and FOV. With `CamPose.of(pos, yaw, pitch)` the roll is zero and the player's FOV is used. Use `withFov` for a fixed lens, `moved` to offset an existing pose, and `facing` to turn it toward a point. `scene.cameraPose(name)` gives you a pose in world coordinates, so it is ready to pass into a shot. `CamPose.lerp` samples between two poses, and `CamPose.spline` samples a multi-point curve if you need to do that directly.

```java
CamPose wide = scene.cameraPose("main");
CamPose side = scene.cameraPose("side");

scene.show(Shot.still(wide), Transition.CUT);
scene.show(Shot.move(wide, side, 120, Ease.SMOOTH), Transition.CUT);
```

The movement takes about six seconds. The cut in the second line sets the transition into the shot. The `120` sets the actual movement from `wide` to `side`.

- `Shot.still(pose)` holds one pose. A still shot can still look at a moving target or follow an entity.
- `Shot.move(from, to, ticks, ease)` moves between two poses. Add `.thereAndBack()` to repeat it forwards and backwards.
- `Shot.path(List.of(a, b, c), ticks, ease)` takes a smooth curve through the poses in order. The duration is for the full way through, and longer stretches and bigger turns get more of that time. Preview your path in-game. A curve can bow out beyond the direct line between markers.
- `Ease.LINEAR` keeps steady progress, `SMOOTH` eases in and out, `IN` starts slowly and `OUT` slows toward the end. FOV and roll are interpolated as the camera moves.

`Shot` values are immutable. If you call `shot.shaking(0.5f)` or `shot.lookingAt(host)`, pass the returned shot to `show`. `first()` and `last()` read its endpoint poses, and `at(progress, playerFov)` samples the pose at a number of ticks after the shot starts, before applying a live look target or follow target.

## Keep a subject in the frame

`.lookingAt(host)` turns the lens toward the entity's eyes while the shot runs. `.lookingAt(point)` aims at a fixed point in world coordinates. Use `.following(entity)` when you want the camera to move with the entity. With following, the pose positions are offsets from the entity's feet, so start with offsets like `(0, 2, -4)`. Use both together if you want to move with the host and keep them in frame.

`.shaking(0.5f)` adds a slight hand-held drift in degrees. Its strength follows the viewer's Screen Effects setting. At 0%, the shake disappears.

## Give one person a different view

```java
scene.camera("main", Transition.CUT);                    // The shared view.
scene.camera(host, "side", Transition.blend(30));        // Only the host.
scene.showShared(host, Transition.blend(30));           // Back on the shared shot.
```

The shared shot keeps running while the host is on their own angle. A player joining late sees the current point in the shared shot. Use `scene.show(player, shot, transition)` for a moving private shot, `scene.shot()` to read the shared one, or `scene.shot(player)` to read the effective one for a player.

`scene.look(CueLook.SCENE)` lets people see their own body and chat. `CueLook.FILM` adds cinema bars and hides both. For a shot that still shows the viewer in the cast, use `new CueLook(true, false, true)`. Its arguments are `self`, `chat`, and `bars` in that order. `scene.fade(1, 20)` covers the picture in black while the shot runs underneath. `scene.fade(0, 20)` brings it back.

The HUD, hand, and outline disappear during a CueLib shot. The camera locks movement and clicking. Chat can remain visible depending on the look. Toasts wait until the shot ends.

## Drive the camera on one client

Use `CueCamera` for a local cutscene, such as a view from a client-side mod when the server does not run CueLib. Keep these calls in client code. They control the camera and local presentation, while scene membership and returning players to their previous location belong to the server.

```java
CueCamera.play(Shot.move(start, end, 100, Ease.SMOOTH),
        Transition.fade(30), CueLook.FILM);
CueCamera.subtitle(Component.literal("Back at the campfire"), 80);
```

After your own sequence reaches its end, call `CueCamera.stop(Transition.blend(40))` to return the view to the player. `stop` takes a transition, so call it when you're ready to finish, rather than directly after `play` in the same tick.

Use `subtitle(text, ticks)`, `fade(black, ticks)`, and `music(soundEvent, volume)` to layer effects. `music(null, 0)` releases local music control. `skippable(callback)` registers what should happen when the player holds Jump. That callback should clean up your sequence and end the camera if appropriate. `skippable(null)` removes the prompt. `active()`, `look()`, and `shot()` let you read the camera's current state. Pausing an integrated game pauses the local shot clock.
