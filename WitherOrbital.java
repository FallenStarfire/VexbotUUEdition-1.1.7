package com.example.nullarmy;

import net.minecraft.entity.projectile.WitherSkullEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Wither skull orbitals: skulls spawn in a bowl/plate already moving, each with a manual velocity
 * pointing away from the bowl's centre, so the whole thing spreads out in every direction.
 */
public class WitherOrbital {
    private static final double GOLDEN = Math.PI * (3 - Math.sqrt(5));

    // NORMAL: bowl (lower half of a sphere), 5 volleys, 30s apart
    static final int N_COUNT = 2050, N_VOLLEYS = 5, N_INTERVAL = 30 * 20;
    static final double N_THETA = Math.toRadians(75); // how much of the sphere the bowl covers (90 = half sphere)
    static final double N_RADIUS = 26, N_HEIGHT = 35, N_SPEED = 1.6;
    // STRIKE: circular plate, several layers right after each other, 5 volleys, 8s apart
    static final int S_LAYERS = 8, S_PER_LAYER = 350, S_LAYER_GAP = 2, S_VOLLEYS = 5, S_INTERVAL = 8 * 20;
    static final double S_RADIUS = 22, S_DEPTH = 3, S_HEIGHT = 20, S_SPEED = 2.2;

    /** A skull whose velocity we control by hand every tick (fixed outward launch vector). */
    private static final class Locked {
        final WitherSkullEntity skull; final Vec3d vel;
        Locked(WitherSkullEntity s, Vec3d v) { skull = s; vel = v; }
    }
    private static final List<Locked> LOCKED = new ArrayList<>();

    /** START of every server tick, before entities move: undo any explosion push so the path stays ours. */
    public static void lockTick() {
        Iterator<Locked> it = LOCKED.iterator();
        while (it.hasNext()) {
            Locked l = it.next();
            if (l.skull.isRemoved()) { it.remove(); continue; }
            l.skull.setVelocity(l.vel);
        }
    }

    public static void fire(ServerPlayerEntity p, String mode, Vec3d target) {
        ServerWorld sw = (ServerWorld) p.getEntityWorld();
        boolean strike = mode.equals("strike");
        int volleys = strike ? S_VOLLEYS : N_VOLLEYS, interval = strike ? S_INTERVAL : N_INTERVAL;
        for (int v = 0; v < volleys; v++) {
            final int n = v + 1;
            Scheduler.later(Math.max(1, v * interval), () -> {
                if (strike) strikeVolley(sw, p, target); else normalVolley(sw, p, target);
                p.sendMessage(Text.literal("Wither Orbital (" + mode + "): volley " + n + "/" + volleys), true);
            });
        }
    }

    private static void normalVolley(ServerWorld sw, ServerPlayerEntity p, Vec3d t) {
        double R = N_RADIUS;
        Vec3d c = new Vec3d(t.x, t.y + N_HEIGHT + R, t.z); // centre of the bowl's sphere
        for (Vec3d pos : Launch.bowl(c, R, N_THETA, N_COUNT))
            skull(sw, p, pos, Launch.velocity(pos, c, N_SPEED));   // spawned already moving, outward in every direction
    }

    private static void strikeVolley(ServerWorld sw, ServerPlayerEntity p, Vec3d t) {
        // push point sits above the middle of the plate, so everything spreads down and outward
        Vec3d c = new Vec3d(t.x, t.y + S_HEIGHT + S_RADIUS * 0.9, t.z);
        for (int layer = 0; layer < S_LAYERS; layer++) {
            Scheduler.later(Math.max(1, layer * S_LAYER_GAP), () -> {
                for (int j = 0; j < S_PER_LAYER; j++) {
                    double rr = S_RADIUS * Math.sqrt((j + 0.5) / S_PER_LAYER), a = j * GOLDEN;
                    double rim = S_DEPTH * (rr / S_RADIUS) * (rr / S_RADIUS); // rim slightly higher = shallow plate
                    Vec3d pos = new Vec3d(t.x + Math.cos(a) * rr, t.y + S_HEIGHT + rim, t.z + Math.sin(a) * rr);
                    skull(sw, p, pos, Launch.velocity(pos, c, S_SPEED));
                }
            });
        }
    }

    private static void skull(ServerWorld sw, ServerPlayerEntity owner, Vec3d pos, Vec3d vel) {
        WitherSkullEntity s = new WitherSkullEntity(sw, owner, new Vec3d(0, -1, 0));
        s.setPosition(pos.x, pos.y, pos.z);
        s.setCharged(true);          // blue skull
        s.setVelocity(vel);
        s.setInvulnerable(true);     // other skulls' explosions can't damage/deflect it
        sw.spawnEntity(s);
        LOCKED.add(new Locked(s, vel));
    }
}
