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
    static final double PEARL_SPEED = 1.4;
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
        String kit = o.kit().equalsIgnoreCase("none") ? null : o.kit();

        Set<UUID> before = new HashSet<>();
        for (ServerPlayerEntity x : sw.getPlayers()) before.add(x.getUuid());
        List<UUID> army = new ArrayList<>();
        Set<UUID> seen = new HashSet<>();
        ARMIES.put(id, army);

        if (o.nullMode()) {
            // spawn the nulls directly through VexBot's own null code: jumbled names + black skin, no portals
            try {
                NullSpawner.spawn(server, dim, at, o.count(), kit);
            } catch (Exception e) {
                p.sendMessage(Text.literal("Orbital: could not spawn nulls (" + e + "). Is VexBot 3.2.0 installed?"), false);
            }
        } else {
            for (int i = 0; i < o.count(); i++) run(server, dim, "vexbot spawn " + pos);
        }
        p.sendMessage(Text.literal("Orbital: spawning " + o.count() + " bots..."), false);

        // bots can appear over several seconds, so keep collecting new ones for ~10s
        final int polls = 10;
        for (int k = 0; k < polls; k++) {
            final boolean last = k == polls - 1;
            Scheduler.later(40 + k * 20, () -> {
                for (ServerPlayerEntity x : sw.getPlayers()) {
                    if (before.contains(x.getUuid()) || seen.contains(x.getUuid()) || x.getEntityPos().distanceTo(at) > 64) continue;
                    seen.add(x.getUuid());
                    army.add(x.getUuid());
                    String nm = x.getGameProfile().name();
                    if (!o.team().equalsIgnoreCase("none")) run(server, dim, "vexbot teamjoin " + o.team() + " " + nm);
                    if (!o.nullMode() && kit != null) run(server, dim, "vexbot givekitid " + nm + " " + kit);
                }
                if (last) p.sendMessage(Text.literal("Orbital ready: " + army.size() + " bots. Cast the rod and pull it in."), false);
            });
        }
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
        Vec3d c = new Vec3d(pull.x, pull.y + PEARL_HEIGHT + R, pull.z); // centre of the bowl
        for (int i = 0; i < n; i++) {
            double t = (i + 0.5) / n, y = -t, r = Math.sqrt(1 - y * y), a = i * GOLDEN;
            Vec3d pos = new Vec3d(c.x + Math.cos(a) * r * R, c.y + y * R, c.z + Math.sin(a) * r * R);
            EnderPearlEntity pearl = new EnderPearlEntity(sw, bots.get(i), new ItemStack(Items.ENDER_PEARL));
            pearl.setPosition(pos.x, pos.y, pos.z);
            // spawned already moving: away from the bowl's centre, spreading out in every direction
            pearl.setVelocity(Launch.velocity(pos, c, PEARL_SPEED));
            sw.spawnEntity(pearl);
        }
        p.sendMessage(Text.literal("Orbital: " + n + " pearls launched."), true);
    }

    static void run(MinecraftServer server, String dim, String cmd) {
        server.getCommandManager().parseAndExecute(server.getCommandSource(), "execute in " + dim + " run " + cmd);
    }
}
