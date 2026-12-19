package com.example.nullarmy;

import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

/** Helpers for the orbitals: bowl layout and the outward launch velocity. */
public class Launch {
    /** Straight away from the bowl's centre, like an explosion push, in every direction. */
    public static Vec3d velocity(Vec3d pos, Vec3d center, double speed) {
        Vec3d d = pos.subtract(center);
        double len = d.length();
        d = len < 1.0E-6 ? new Vec3d(0, -1, 0) : d.multiply(1.0 / len);
        return d.multiply(speed);
    }

    /**
     * Bowl made of staggered rings (latitude lines), like the Unstable orbital: concave up, bottom point at
     * centre.y - R, rim at polar angle thetaMax from the bottom. Spacing is even; total is about `target`.
     */
    public static List<Vec3d> bowl(Vec3d c, double R, double thetaMax, int target) {
        double lo = 0.2, hi = 8.0;
        for (int it = 0; it < 40; it++) {           // find the spacing that gives ~target points
            double s = (lo + hi) / 2;
            if (countFor(R, thetaMax, s) > target) lo = s; else hi = s;
        }
        double s = hi;
        int rings = Math.max(1, (int) Math.round(R * thetaMax / s));
        List<Vec3d> out = new ArrayList<>(target + 64);
        out.add(new Vec3d(c.x, c.y - R, c.z));      // very bottom
        for (int k = 1; k <= rings; k++) {
            double th = thetaMax * k / rings;
            int m = Math.max(3, (int) Math.round(2 * Math.PI * R * Math.sin(th) / s));
            double phase = (k % 2) * Math.PI / m;   // stagger every other ring -> chevron pattern
            for (int j = 0; j < m; j++) {
                double ph = phase + 2 * Math.PI * j / m;
                out.add(new Vec3d(c.x + R * Math.sin(th) * Math.cos(ph), c.y - R * Math.cos(th), c.z + R * Math.sin(th) * Math.sin(ph)));
            }
        }
        return out;
    }

    private static int countFor(double R, double thetaMax, double s) {
        int rings = Math.max(1, (int) Math.round(R * thetaMax / s)), n = 1;
        for (int k = 1; k <= rings; k++) n += Math.max(3, (int) Math.round(2 * Math.PI * R * Math.sin(thetaMax * k / rings) / s));
        return n;
    }
}
