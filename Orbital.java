package com.example.nullarmy;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.projectile.thrown.EnderPearlEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;

import java.util.*;

public class Orbital {
    public static final String ROD_NAME = "Ender Pearl Orbital";
    static final String TAG = "nullarmy_orbital";
    static final double PEARL_HEIGHT = 60.0;
    private static final double GOLDEN = Math.PI * (3 - Math.sqrt(5));
    /** rod id -> the bots that rod spawned (in memory; cleared on restart) */
    private static final Map<String, List<UUID>> ARMIES = new HashMap<>();

    public record Opts(boolean nullMode, int count, String team, String kit) {}

    /** Big bowl, grows with the army so pearls never clump. */
    static double radiusFor(int count) { return Math.min(80, Math.max(16, 8 + Math.sqrt(count) * 3)); }

    /** kind = "pearl" or "wither". One durability left (63/64 used) - it breaks after a single pull. */
    public static ItemStack makeRod(String id, String kind, String mode, String displayName) {
        ItemStack rod = new ItemStack(Items.FISHING_ROD);
        rod.set(DataComponentTypes.CUSTOM_NAME, Text.literal(displayName).setStyle(Style.EMPTY.withItalic(false)));
        rod.setDamage(63);
        NbtCompound n = new NbtCompound();
        n.putBoolean(TAG, true);
        n.putString("id", id);
        n.putString("kind", kind);
        n.putString("mode", mode);
        rod.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(n));
        return rod;
    }

    public static NbtCompound data(ItemStack s) {
        if (!s.isOf(Items.FISHING_ROD)) return null;
        NbtComponent c = s.get(DataComponentTypes.CUSTOM_DATA);
        if (c == null) return null;
        NbtCompound n = c.copyNbt();
        return n.contains(TAG) ? n : null;
    }

    /** /vexbot null weapons enderpearl_orbital ...: give the rod and spawn the whole army right now. */
    public static void give(ServerPlayerEntity p, Opts o) {
        MinecraftServer server = p.getEntityWorld().getServer();
        ServerWorld sw = (ServerWorld) p.getEntityWorld();
        String id = UUID.randomUUID().toString();
        p.getInventory().offerOrDrop(makeRod(id, "pearl", "", ROD_NAME));

        String dim = sw.getRegistryKey().getValue().toString();
        Vec3d at = p.getEntityPos();
        String pos = String.format(Locale.ROOT, "%.2f %.2f %.2f", at.x, at.y, at.z);
        String kit = o.kit().equalsIgnoreCase("none") ? "" : " " + o.kit();

        Set<UUID> before = new HashSet<>();
        for (ServerPlayerEntity x : sw.getPlayers()) before.add(x.getUuid());

        if (o.nullMode()) {
            int left = o.count();
            while (left > 0) { // VexBot spawns at most 50 nulls per call
                int b = Math.min(50, left);
                run(server, dim, "vexbot nullportalspawn " + pos + " " + b + kit);
                left -= b;
            }
        } else {
            for (int i = 0; i < o.count(); i++) run(server, dim, "vexbot spawn " + pos);
        }

        int wait = Math.min(400, 60 + o.count());
        p.sendMessage(Text.literal("Orbital: spawning " + o.count() + " bots..."), false);
        Scheduler.later(wait, () -> {
            List<UUID> army = new ArrayList<>();
            for (ServerPlayerEntity x : sw.getPlayers()) {
                if (before.contains(x.getUuid()) || x.getEntityPos().distanceTo(at) > 64) continue;
                army.add(x.getUuid());
                String nm = x.getGameProfile().name();
                if (!o.team().equalsIgnoreCase("none")) run(server, dim, "vexbot teamjoin " + o.team() + " " + nm);
                if (!o.nullMode() && !o.kit().equalsIgnoreCase("none")) run(server, dim, "vexbot givekitid " + nm + " " + o.kit());
            }
            ARMIES.put(id, army);
            p.sendMessage(Text.literal("Orbital ready: " + army.size() + " bots. Cast the rod and pull it in."), false);
        });
    }

    /** Pulling the rod: launch every bot's real ender pearl into a big bowl above the pull point. */
    public static void fire(ServerPlayerEntity p, NbtCompound rod, Vec3d pull) {
        ServerWorld sw = (ServerWorld) p.getEntityWorld();
        List<UUID> ids = ARMIES.get(rod.getString("id", ""));
        if (ids == null) { p.sendMessage(Text.literal("Orbital: army not ready yet (or it's gone)."), true); return; }
        MinecraftServer server = sw.getServer();
        List<ServerPlayerEntity> bots = new ArrayList<>();
        for (UUID u : ids) {
            ServerPlayerEntity b = server.getPlayerManager().getPlayer(u);
            if (b != null && b.isAlive() && b.getEntityWorld() == sw) bots.add(b);
        }
        int n = bots.size();
        if (n == 0) { p.sendMessage(Text.literal("Orbital: no bots left in this dimension."), true); return; }
        double R = radiusFor(n);
        double cy = pull.y + PEARL_HEIGHT + R; // lowest point of the bowl is PEARL_HEIGHT above the pull
        for (int i = 0; i < n; i++) {
            double t = (i + 0.5) / n, y = -t, r = Math.sqrt(1 - y * y), a = i * GOLDEN;
            EnderPearlEntity pearl = new EnderPearlEntity(sw, bots.get(i), new ItemStack(Items.ENDER_PEARL));
            pearl.setPosition(pull.x + Math.cos(a) * r * R, cy + y * R, pull.z + Math.sin(a) * r * R);
            pearl.setVelocity(0, -0.2, 0);
            sw.spawnEntity(pearl);
        }
        p.sendMessage(Text.literal("Orbital: " + n + " pearls launched."), true);
    }

    private static void run(MinecraftServer server, String dim, String cmd) {
        server.getCommandManager().parseAndExecute(server.getCommandSource(), "execute in " + dim + " run " + cmd);
    }
}
