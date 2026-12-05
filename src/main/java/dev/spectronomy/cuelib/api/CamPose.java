package dev.spectronomy.cuelib.api;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * where a camera stands and where it looks. yaw and pitch work like a player's (yaw 0 looks south, pitch 90 looks
 * straight down), roll tilts the picture. fov 0 means "whatever the player has in their settings".
 */
public record CamPose(Vec3 pos, float yaw, float pitch, float roll, float fov) {
    public static CamPose of(Vec3 pos, float yaw, float pitch) { return new CamPose(pos, yaw, pitch, 0, 0); }

    public CamPose withFov(float fov) { return new CamPose(pos, yaw, pitch, roll, fov); }

    public CamPose moved(Vec3 by) { return new CamPose(pos.add(by), yaw, pitch, roll, fov); }

    /** the same spot, turned to look straight at target */
    public CamPose facing(Vec3 target) {
        Vec3 d = target.subtract(pos);
        if (d.lengthSqr() < 1e-6) return this;
        return new CamPose(pos, (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90, (float) (-Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG), roll, fov);
    }

    /** k from 0 to 1. yaw takes the short way round, and a fov of 0 counts as playerFov while blending. */
    public static CamPose lerp(CamPose a, CamPose b, float k, float playerFov) {
        float fov = a.fov <= 0 && b.fov <= 0 ? 0 : Mth.lerp(k, a.fov > 0 ? a.fov : playerFov, b.fov > 0 ? b.fov : playerFov);
        return new CamPose(a.pos.lerp(b.pos, k), a.yaw + Mth.wrapDegrees(b.yaw - a.yaw) * k,
                Mth.lerp(k, a.pitch, b.pitch), Mth.lerp(k, a.roll, b.roll), fov);
    }

    /**
     * a smooth curve through every pose (catmull-rom), k from 0 to 1. each stretch gets time by how far the camera
     * moves or turns on it, so the speed stays even instead of rushing through the short bits.
     */
    public static CamPose spline(List<CamPose> ps, float k, float playerFov) {
        int n = ps.size();
        if (n == 1) return ps.get(0);
        double[] at = new double[n];
        for (int i = 1; i < n; i++) {
            CamPose a = ps.get(i - 1), b = ps.get(i);
            double turn = Math.abs(Mth.wrapDegrees(b.yaw - a.yaw)) + Math.abs(b.pitch - a.pitch);
            at[i] = at[i - 1] + Math.max(1e-3, Math.max(a.pos.distanceTo(b.pos), turn / 30)); // 30 degrees of turning weigh like a block of moving
        }
        double d = Mth.clamp(k, 0, 1) * at[n - 1];
        int i = 0;
        while (i < n - 2 && d > at[i + 1]) i++;
        float u = (float) ((d - at[i]) / (at[i + 1] - at[i]));
        CamPose p0 = ps.get(Math.max(0, i - 1)), p1 = ps.get(i), p2 = ps.get(i + 1), p3 = ps.get(Math.min(n - 1, i + 2));
        // yaw unwrapped around p1, so every step turns the short way
        float y1 = p1.yaw, y0 = y1 - Mth.wrapDegrees(p1.yaw - p0.yaw), y2 = y1 + Mth.wrapDegrees(p2.yaw - p1.yaw), y3 = y2 + Mth.wrapDegrees(p3.yaw - p2.yaw);
        boolean anyFov = ps.stream().anyMatch(p -> p.fov > 0);
        return new CamPose(new Vec3(cr(p0.pos.x, p1.pos.x, p2.pos.x, p3.pos.x, u), cr(p0.pos.y, p1.pos.y, p2.pos.y, p3.pos.y, u), cr(p0.pos.z, p1.pos.z, p2.pos.z, p3.pos.z, u)),
                (float) cr(y0, y1, y2, y3, u), (float) cr(p0.pitch, p1.pitch, p2.pitch, p3.pitch, u), (float) cr(p0.roll, p1.roll, p2.roll, p3.roll, u),
                anyFov ? (float) cr(fov(p0, playerFov), fov(p1, playerFov), fov(p2, playerFov), fov(p3, playerFov), u) : 0);
    }

    private static float fov(CamPose p, float playerFov) { return p.fov > 0 ? p.fov : playerFov; }

    private static double cr(double a, double b, double c, double d, double u) {
        return 0.5 * (2 * b + (c - a) * u + (2 * a - 5 * b + 4 * c - d) * u * u + (3 * b - a - 3 * c + d) * u * u * u);
    }
}
