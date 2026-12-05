package dev.spectronomy.cuelib.api;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * what the camera does. one pose holds still, two make a straight move, more make a smooth path through all of
 * them. a ping-pong shot (thereAndBack) goes there and back forever, nice for a slow drift behind a lobby menu.
 *
 * <pre>{@code
 * Shot.path(List.of(a, b, c), 200, Ease.SMOOTH).lookingAt(player)   // a crane move that keeps the hero in frame
 * Shot.still(CamPose.of(new Vec3(0, 2, -4), 0, 10)).following(boat)  // rides along, 4 blocks behind
 * }</pre>
 *
 * @param lookAt when set, the camera turns to face it whatever the poses say
 * @param follow an entity id: the poses are then offsets from where that entity is, -1 for none
 * @param shake how much the camera drifts like it's held by hand, 0 for a tripod (see shaking)
 */
public record Shot(List<CamPose> points, int ticks, Ease ease, boolean pingPong, @Nullable Target lookAt, int follow, float shake) {
    /** an entity (its eyes) by id, or a fixed point when entity is -1 */
    public record Target(int entity, Vec3 point) {}

    public Shot {
        if (points.isEmpty()) throw new IllegalArgumentException("a shot needs at least one pose");
        points = List.copyOf(points);
        ticks = points.size() == 1 ? 0 : Math.max(1, ticks);
    }

    public static Shot still(CamPose at) { return new Shot(List.of(at), 0, Ease.LINEAR, false, null, -1, 0); }

    public static Shot move(CamPose from, CamPose to, int ticks, Ease ease) { return new Shot(List.of(from, to), ticks, ease, false, null, -1, 0); }

    /** through every pose in order, on a smooth curve, in ticks overall */
    public static Shot path(List<CamPose> points, int ticks, Ease ease) { return new Shot(points, ticks, ease, false, null, -1, 0); }

    public Shot thereAndBack() { return new Shot(points, ticks, ease, true, lookAt, follow, shake); }

    /** keeps this entity's eyes in the middle of the picture */
    public Shot lookingAt(Entity e) { return new Shot(points, ticks, ease, pingPong, new Target(e.getId(), Vec3.ZERO), follow, shake); }

    public Shot lookingAt(Vec3 point) { return new Shot(points, ticks, ease, pingPong, new Target(-1, point), follow, shake); }

    /** the poses become offsets from this entity's feet, so the camera rides along with it */
    public Shot following(Entity e) { return new Shot(points, ticks, ease, pingPong, lookAt, e.getId(), shake); }

    /**
     * a hand-held camera: a slow, layered drift of a degree or so at 1, never jitter. players who turned "screen
     * effects" down in their settings get less of it
     */
    public Shot shaking(float amount) { return new Shot(points, ticks, ease, pingPong, lookAt, follow, Math.max(0, amount)); }

    public CamPose first() { return points.get(0); }

    public CamPose last() { return points.get(points.size() - 1); }

    /** the pose t ticks after the shot began, before lookAt and follow (those need the world, the client does them) */
    public CamPose at(float t, float playerFov) {
        if (points.size() == 1) return points.get(0);
        float k = Math.max(0, t) / ticks;
        if (pingPong) {
            k %= 2;
            if (k > 1) k = 2 - k;
        }
        k = ease.apply(k);
        return points.size() == 2 ? CamPose.lerp(points.get(0), points.get(1), k, playerFov) : CamPose.spline(points, k, playerFov);
    }
}
