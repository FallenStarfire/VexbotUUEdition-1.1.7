package com.example.nullarmy;

import net.minecraft.entity.projectile.WitherSkullEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Wither skull orbitals: real blue wither skulls rained from the sky like a wither cannon. */
public class WitherOrbital {
    private static final double GOLDEN = Math.PI * (3 - Math.sqrt(5));

    // NORMAL: big bowl (lower half of a sphere), ~1250 skulls, a volley every 30s, 5 volleys
    static final int N_COUNT = 2750, N_VOLLEYS = 5, N_INTERVAL = 30 * 20;
    static final double N_RADIUS = 26, N_HEIGHT = 35;
    // STRIKE: flat bowl / plate, several layers fired right after each other, a volley every 8s, 5 volleys
    static final int S_LAYERS = 8, S_PER_LAYER = 350, S_LAYER_GAP = 2, S_VOLLEYS = 5, S_INTERVAL = 8 * 20;
    static final double S_RADIUS = 22, S_DEPTH = 3, S_HEIGHT = 20;

    /** Skulls that must keep falling straight down no matter what explodes next to them. */
    private record Locked(WitherSkullEntity skull, double speed) {}
    private static final List<Locked> LOCKED = new ArrayList<>();

    /** Called at the START of every server tick, before entities move: undo any explosion push/deflection. */
    public static void lockTick() {
        Iterator<Locked> it = LOCKED.iterator();
        while (it.hasNext()) {
            Locked l = it.next();
            if (l.skull().isRemoved()) { it.remove(); continue; }
            l.skull().setVelocity(0, l.speed(), 0);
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
        double R = N_RADIUS, cy = t.y + N_HEIGHT + R; // bowl bottom is N_HEIGHT above the target
        for (int i = 0; i < N_COUNT; i++) {
            double f = (i + 0.5) / N_COUNT, y = -f, r = Math.sqrt(1 - y * y), a = i * GOLDEN;
            skull(sw, p, t.x + Math.cos(a) * r * R, cy + y * R, t.z + Math.sin(a) * r * R, -0.8);
        }
    }

    private static void strikeVolley(ServerWorld sw, ServerPlayerEntity p, Vec3d t) {
        for (int layer = 0; layer < S_LAYERS; layer++) {
            Scheduler.later(Math.max(1, layer * S_LAYER_GAP), () -> {
                for (int j = 0; j < S_PER_LAYER; j++) {
                    double rr = S_RADIUS * Math.sqrt((j + 0.5) / S_PER_LAYER), a = j * GOLDEN;
                    double rim = S_DEPTH * (rr / S_RADIUS) * (rr / S_RADIUS); // edges slightly higher = flat bowl
                    skull(sw, p, t.x + Math.cos(a) * rr, t.y + S_HEIGHT + rim, t.z + Math.sin(a) * rr, -2.5);
                }
            });
        }
    }

    private static void skull(ServerWorld sw, ServerPlayerEntity owner, double x, double y, double z, double speed) {
        WitherSkullEntity s = new WitherSkullEntity(sw, owner, new Vec3d(0, -1, 0));
        s.setPosition(x, y, z);
        s.setCharged(true); // blue skull
        s.setVelocity(0, speed, 0);
        s.setInvulnerable(true); // other skulls' explosions can't damage/deflect it
        sw.spawnEntity(s);
        LOCKED.add(new Locked(s, speed));
    }
}
