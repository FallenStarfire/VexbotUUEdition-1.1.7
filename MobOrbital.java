package com.example.nullarmy;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.UUID;

/** Mob orbital: any mob you choose, dropped in a bowl that spreads outward - same mechanics as the other orbitals. */
public class MobOrbital {
    static final int DEFAULT_COUNT = 50;
    static final double HEIGHT = 35, SPEED = 1.0;
    static final double THETA = Math.toRadians(75);
    private static final Random RNG = new Random();

    public static ItemStack makeRod(Identifier mob, int count) {
        String pretty = capitalise(mob.getPath().replace('_', ' '));
        ItemStack rod = Orbital.makeRod(UUID.randomUUID().toString(), "mob", mob.toString(), "Mob Orbital (" + pretty + ")");
        NbtComponent c = rod.get(DataComponentTypes.CUSTOM_DATA);
        NbtCompound n = c == null ? new NbtCompound() : c.copyNbt();
        n.putString("mob", mob.toString());
        n.putInt("count", count);
        rod.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(n));
        return rod;
    }

    public static void fire(ServerPlayerEntity p, NbtCompound rod, Vec3d pull) {
        ServerWorld sw = (ServerWorld) p.getEntityWorld();
        MinecraftServer server = sw.getServer();
        String dim = sw.getRegistryKey().getValue().toString();
        String mob = rod.getString("mob", "minecraft:zombie");
        int count = Math.max(1, rod.getInt("count", DEFAULT_COUNT));

        double R = Math.max(6, Math.sqrt(count * 1.4));            // 50 mobs -> bowl about 8 blocks wide
        Vec3d c = new Vec3d(pull.x, pull.y + HEIGHT + R, pull.z);  // centre of the bowl's sphere
        List<Vec3d> pts = new ArrayList<>(Launch.bowl(c, R, THETA, count));
        while (pts.size() > count) pts.remove(pts.size() - 1);                  // exactly `count` mobs
        while (pts.size() < count) {
            Vec3d b = pts.get(RNG.nextInt(pts.size()));
            pts.add(b.add((RNG.nextDouble() - 0.5) * 0.8, (RNG.nextDouble() - 0.5) * 0.4, (RNG.nextDouble() - 0.5) * 0.8));
        }
        for (Vec3d pos : pts) {
            Vec3d v = Launch.velocity(pos, c, SPEED);               // outward from the centre, every direction
            // summon = VexBot-independent and fully initialises every mob type.
            // Resistance V for 6s so the fall from the bowl doesn't kill them.
            Orbital.run(server, dim, String.format(Locale.ROOT,
                "summon %s %.2f %.2f %.2f {Motion:[%.3fd,%.3fd,%.3fd],PersistenceRequired:1b,"
                    + "active_effects:[{id:\"minecraft:resistance\",amplifier:4,duration:120,show_particles:0b}]}",
                mob, pos.x, pos.y, pos.z, v.x, v.y, v.z));
        }
        p.sendMessage(Text.literal("Mob Orbital: " + count + " x " + mob + " launched."), true);
    }

    private static String capitalise(String s) {
        StringBuilder b = new StringBuilder();
        for (String w : s.split(" ")) if (!w.isEmpty()) b.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1)).append(' ');
        return b.toString().trim();
    }
}
