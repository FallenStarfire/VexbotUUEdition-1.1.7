package com.example.nullarmy;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.Vec3d;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Random;

/**
 * Spawns VexBot nulls directly - no portals, no /vexbot null portalspawn.
 * It calls VexBot's own private spawnOneNull(), so the nulls get VexBot's jumbled names, the black skin,
 * the null team and the configured soldier / commander / special / leader kits.
 * Written against VexBot 3.2.0.
 */
public class NullSpawner {
    private static final Random RNG = new Random();

    // Default kit codes that VexBot 3.2.0 embeds in VexBotCommand (constant-pool string entries).
    private static final int POOL_SOLDIER = 190, POOL_COMMANDER = 208, POOL_SPECIAL = 205, POOL_SPOKE = 211, POOL_JAMATOP = 223;

    public static void spawn(MinecraftServer server, String dim, Vec3d at, int count, String kitCode) throws Exception {
        try {
            Class<?> vbc = Class.forName("vexbot.command.VexBotCommand");
            Class<?> ranksCls = Class.forName("vexbot.command.VexBotCommand$NullRanks");
            Class<?> settings = Class.forName("vexbot.BotSettings");

            Method decode = vbc.getDeclaredMethod("decodeKit", MinecraftServer.class, String.class);
            decode.setAccessible(true);
            Method spawnOne = vbc.getDeclaredMethod("spawnOneNull", MinecraftServer.class, ranksCls, Vec3d.class, String.class, Random.class);
            spawnOne.setAccessible(true);
            Constructor<?> ctor = ranksCls.getDeclaredConstructor();
            ctor.setAccessible(true);
            Object ranks = ctor.newInstance();

            String defSoldier = pool(vbc, POOL_SOLDIER);
            String sCode = !blank(kitCode) ? kitCode : (!SoldierKit.get().isEmpty() ? SoldierKit.get() : defSoldier);
            Object[] soldier = kit(decode, server, sCode);
            if (soldier == null) soldier = kit(decode, server, defSoldier);
            if (soldier != null) { set(ranks, "soldierKit", soldier[0]); set(ranks, "soldierEnder", soldier[1]); }

            // leader (jamatoP / SpokeIsHere)
            boolean spoke = "spoke".equalsIgnoreCase((String) getStatic(settings, "nullPortalLeader"));
            set(ranks, "leaderName", spoke ? "SpokeIsHere" : "jamatoP");
            String spokeKit = (String) getStatic(settings, "nullPortalSpokeKit");
            String lCode = spoke ? (blank(spokeKit) ? pool(vbc, POOL_SPOKE) : spokeKit) : pool(vbc, POOL_JAMATOP);
            Object[] leader = kit(decode, server, lCode);
            if (leader == null) leader = kit(decode, server, pool(vbc, POOL_JAMATOP));
            if (leader != null) { set(ranks, "leaderKit", leader[0]); set(ranks, "leaderEnder", leader[1]); }

            // commanders and specials start with the soldier kit, then use their own configured kit
            if (soldier != null) {
                set(ranks, "cmdKit", soldier[0]); set(ranks, "cmdEnder", soldier[1]);
                set(ranks, "specKit", soldier[0]); set(ranks, "specEnder", soldier[1]);
            }
            String cc = (String) getStatic(settings, "nullPortalCommanderKit");
            Object[] cmd = kit(decode, server, blank(cc) ? pool(vbc, POOL_COMMANDER) : cc);
            if (cmd != null) { set(ranks, "cmdKit", cmd[0]); set(ranks, "cmdEnder", cmd[1]); }
            String sc = (String) getStatic(settings, "nullPortalSpecialKit");
            Object[] spec = kit(decode, server, blank(sc) ? pool(vbc, POOL_SPECIAL) : sc);
            if (spec != null) { set(ranks, "specKit", spec[0]); set(ranks, "specEnder", spec[1]); }

            // always use the black null skin for these
            Field skin = settings.getDeclaredField("nullPortalSkin");
            skin.setAccessible(true);
            boolean prevSkin = skin.getBoolean(null);
            skin.setBoolean(null, true);
            try {
                double spread = Math.min(25, 2 + Math.sqrt(count) * 0.6);
                for (int i = 0; i < count; i++) {
                    double a = RNG.nextDouble() * Math.PI * 2, r = Math.sqrt(RNG.nextDouble()) * spread;
                    Vec3d p = new Vec3d(at.x + Math.cos(a) * r, at.y, at.z + Math.sin(a) * r);
                    spawnOne.invoke(null, server, ranks, p, dim, RNG);
                }
            } finally {
                skin.setBoolean(null, prevSkin);
            }
        } catch (InvocationTargetException e) {
            throw e.getCause() instanceof Exception ex ? ex : e;
        }
    }

    private static boolean blank(String s) { return s == null || s.isBlank(); }

    private static Object[] kit(Method decode, MinecraftServer server, String code) throws Exception {
        if (blank(code)) return null;
        Object sk = decode.invoke(null, server, code.strip());
        if (sk == null) return null;
        Method stacks = sk.getClass().getMethod("stacks"); stacks.setAccessible(true);
        Method ender = sk.getClass().getMethod("ender"); ender.setAccessible(true);
        return new Object[]{stacks.invoke(sk), ender.invoke(sk)};
    }

    private static void set(Object o, String field, Object v) throws Exception {
        Field f = o.getClass().getDeclaredField(field);
        f.setAccessible(true);
        f.set(o, v);
    }

    private static Object getStatic(Class<?> c, String field) throws Exception {
        Field f = c.getDeclaredField(field);
        f.setAccessible(true);
        return f.get(null);
    }

    /** Reads a string constant of VexBotCommand straight from its class file (VexBot's built-in default kit codes). */
    private static String pool(Class<?> vbc, int index) {
        try (InputStream in = vbc.getClassLoader().getResourceAsStream("vexbot/command/VexBotCommand.class")) {
            if (in == null) return null;
            DataInputStream d = new DataInputStream(new BufferedInputStream(in));
            d.readInt(); d.readUnsignedShort(); d.readUnsignedShort();
            int n = d.readUnsignedShort();
            String[] utf = new String[n];
            int[] strRef = new int[n];
            for (int i = 1; i < n; i++) {
                int tag = d.readUnsignedByte();
                switch (tag) {
                    case 1 -> utf[i] = d.readUTF();
                    case 3, 4, 9, 10, 11, 12, 17, 18 -> d.readInt();
                    case 5, 6 -> { d.readLong(); i++; }
                    case 7, 16, 19, 20 -> d.readUnsignedShort();
                    case 8 -> strRef[i] = d.readUnsignedShort();
                    case 15 -> { d.readUnsignedByte(); d.readUnsignedShort(); }
                    default -> { return null; }
                }
            }
            String s = index < n && strRef[index] > 0 ? utf[strRef[index]] : null;
            return s != null && s.startsWith("VBK3:") ? s : null;
        } catch (Exception e) {
            return null;
        }
    }
}
