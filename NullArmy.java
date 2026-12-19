package com.example.nullarmy;

import com.mojang.brigadier.arguments.*;
import com.mojang.brigadier.builder.ArgumentBuilder;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.command.CommandSource;
import net.minecraft.command.argument.IdentifierArgumentType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.projectile.FishingBobberEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import java.util.*;
import java.util.function.Predicate;

public class NullArmy implements ModInitializer {
    private static final Map<UUID, Long> COOLDOWN = new HashMap<>();

    /** Reuse VexBot's own gamemaster check so only people who can use /vexbot null can use this. */
    @SuppressWarnings("unchecked")
    private static Predicate<ServerCommandSource> vexbotGamemaster() {
        try {
            var f = Class.forName("vexbot.command.VexBotCommand").getDeclaredField("REQUIRES_GAMEMASTER");
            f.setAccessible(true);
            return (Predicate<ServerCommandSource>) f.get(null);
        } catch (Throwable t) {
            return src -> src.getServer().isSingleplayer();
        }
    }

    @Override
    public void onInitialize() {
        SoldierKit.load();
        ServerTickEvents.START_SERVER_TICK.register(s -> WitherOrbital.lockTick());
        ServerTickEvents.END_SERVER_TICK.register(s -> Scheduler.tick());

        // Register after VexBot so our nodes merge into its existing /vexbot and /vexbot null.
        Identifier late = Identifier.of("vexbotplus", "late");
        CommandRegistrationCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, late);
        CommandRegistrationCallback.EVENT.register(late, (dispatcher, registryAccess, env) -> {
            Predicate<ServerCommandSource> gm = vexbotGamemaster();

            // /vexbot null weapons enderpearl_orbital [<null> [<count> [<team> [<kit>]]]]
            var kit = CommandManager.argument("kit", StringArgumentType.greedyString())  // kit codes contain ":" so no word()
                .executes(c -> give(c.getSource(), BoolArgumentType.getBool(c, "null"), IntegerArgumentType.getInteger(c, "count"),
                    StringArgumentType.getString(c, "team"), StringArgumentType.getString(c, "kit")));
            var team = CommandManager.argument("team", StringArgumentType.word())
                .executes(c -> give(c.getSource(), BoolArgumentType.getBool(c, "null"), IntegerArgumentType.getInteger(c, "count"),
                    StringArgumentType.getString(c, "team"), "none")).then(kit);
            var count = CommandManager.argument("count", IntegerArgumentType.integer(1))
                .executes(c -> give(c.getSource(), BoolArgumentType.getBool(c, "null"), IntegerArgumentType.getInteger(c, "count"), "none", "none"))
                .then(team);
            var isNull = CommandManager.argument("null", BoolArgumentType.bool())
                .executes(c -> give(c.getSource(), BoolArgumentType.getBool(c, "null"), 20, "none", "none")).then(count);
            var orbital = CommandManager.literal("enderpearl_orbital")
                .executes(c -> give(c.getSource(), true, 20, "none", "none")).then(isNull);

            var wither = CommandManager.literal("witherskull_orbital")
                .executes(c -> {
                    c.getSource().sendFeedback(() -> Text.literal("/vexbot null weapons witherskull_orbital <normal|strike>"), false);
                    return 1;
                })
                .then(CommandManager.literal("normal").executes(c -> giveWither(c.getSource(), "normal")))
                .then(CommandManager.literal("strike").executes(c -> giveWither(c.getSource(), "strike")));

            // /vexbot null weapons mob_orbital <mob> [count]   (default 50 mobs)
            var mobOrbital = CommandManager.literal("mob_orbital")
                .executes(c -> {
                    c.getSource().sendFeedback(() -> Text.literal("/vexbot null weapons mob_orbital <mob> [count, default 50]   e.g. zombie, wolf, minecraft:creeper"), false);
                    return 1;
                })
                .then(CommandManager.argument("mob", IdentifierArgumentType.identifier())
                    .suggests((ctx, b) -> CommandSource.suggestIdentifiers(Registries.ENTITY_TYPE.getIds(), b))
                    .executes(c -> giveMob(c.getSource(), IdentifierArgumentType.getIdentifier(c, "mob"), MobOrbital.DEFAULT_COUNT))
                    .then(CommandManager.argument("count", IntegerArgumentType.integer(1, 500))
                        .executes(c -> giveMob(c.getSource(), IdentifierArgumentType.getIdentifier(c, "mob"), IntegerArgumentType.getInteger(c, "count")))));

            var weapons = CommandManager.literal("weapons").requires(gm)
                .executes(c -> {
                    c.getSource().sendFeedback(() -> Text.literal(
                        "/vexbot null weapons enderpearl_orbital <null true|false> <count> <team|none> <kit|none>\n"
                        + "/vexbot null weapons witherskull_orbital <normal|strike>\n"
                        + "/vexbot null weapons mob_orbital <mob> [count]"), false);
                    return 1;
                })
                .then(orbital).then(wither).then(mobOrbital);

            // /vexbot null config soldierkit [<code>|clear]  (merges into VexBot's existing config node)
            var soldierKit = CommandManager.literal("soldierkit").requires(gm)
                .executes(c -> {
                    String k = SoldierKit.get();
                    c.getSource().sendFeedback(() -> Text.literal(k.isEmpty()
                        ? "[Vexbot+] Soldier kit: default null-soldier kit."
                        : "[Vexbot+] Soldier kit set (" + k.length() + " chars)."), false);
                    return 1;
                })
                .then(CommandManager.literal("clear").executes(c -> {
                    SoldierKit.set("");
                    c.getSource().sendFeedback(() -> Text.literal("[Vexbot+] Soldier kit cleared - using the default."), true);
                    return 1;
                }))
                .then(CommandManager.argument("code", StringArgumentType.greedyString()).executes(c -> {
                    String code = StringArgumentType.getString(c, "code").strip();
                    if (!kitReadable(c.getSource(), code)) {
                        c.getSource().sendError(Text.literal("[Vexbot+] That kit code could not be read. It was NOT saved."));
                        return 0;
                    }
                    SoldierKit.set(code);
                    c.getSource().sendFeedback(() -> Text.literal("[Vexbot+] Soldier kit saved. New null soldiers will use it."), true);
                    return 1;
                }));
            dispatcher.register(CommandManager.literal("vexbot").then(CommandManager.literal("null")
                .then(CommandManager.literal("config").then(soldierKit))));

            dispatcher.register(CommandManager.literal("vexbot").then(CommandManager.literal("null").then((ArgumentBuilder<ServerCommandSource, ?>) weapons)));
        });

        // Pulling (reeling in) a tagged rod launches the army's pearls. Casting does nothing.
        UseItemCallback.EVENT.register((player, world, hand) -> {
            if (world.isClient() || !(player instanceof ServerPlayerEntity sp)) return ActionResult.PASS;
            ItemStack s = player.getStackInHand(hand);
            NbtCompound rod = Orbital.data(s);
            if (rod == null) return ActionResult.PASS;
            FishingBobberEntity hook = player.fishHook;
            if (hook == null) return ActionResult.PASS;
            long now = world.getTime();
            if (now - COOLDOWN.getOrDefault(sp.getUuid(), -100L) < 40) return ActionResult.PASS;
            COOLDOWN.put(sp.getUuid(), now);
            Vec3d pull = new Vec3d(hook.getX(), hook.getY(), hook.getZ());
            String kind = rod.getString("kind", "pearl");
            if (kind.equals("wither")) WitherOrbital.fire(sp, rod.getString("mode", "normal"), pull);
            else if (kind.equals("mob")) MobOrbital.fire(sp, rod, pull);
            else Orbital.fire(sp, rod, pull);
            // 1-durability rod: break it right after the pull
            EquipmentSlot slot = hand == Hand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
            Scheduler.later(2, () -> {
                ItemStack cur = sp.getStackInHand(hand);
                if (Orbital.data(cur) != null) cur.damage(1, sp, slot);
            });
            return ActionResult.PASS;
        });
    }

    /** Uses VexBot's own kit decoder when available; if it can't be reached, accept the code. */
    private static boolean kitReadable(ServerCommandSource src, String code) {
        if (code.isEmpty()) return false;
        try {
            var m = Class.forName("vexbot.kit.KitShareCodec").getMethod("decode", net.minecraft.server.MinecraftServer.class, String.class);
            return m.invoke(null, src.getServer(), code) != null;
        } catch (java.lang.reflect.InvocationTargetException e) {
            return false;
        } catch (Throwable t) {
            return true;
        }
    }

    private static int giveMob(ServerCommandSource src, Identifier mob, int count) {
        try {
            ServerPlayerEntity p = src.getPlayerOrThrow();
            if (!Registries.ENTITY_TYPE.containsId(mob)) {
                src.sendError(Text.literal("[Vexbot+] Unknown mob: " + mob + ". Press Tab to see the list."));
                return 0;
            }
            p.getInventory().offerOrDrop(MobOrbital.makeRod(mob, count));
            src.sendFeedback(() -> Text.literal("Gave a Mob Orbital: " + count + " x " + mob + ". Cast it, then pull it in. It breaks after one use."), false);
            return 1;
        } catch (Exception e) {
            src.sendFeedback(() -> Text.literal("Run this as a player."), false);
            return 0;
        }
    }

    private static int giveWither(ServerCommandSource src, String mode) {
        try {
            ServerPlayerEntity p = src.getPlayerOrThrow();
            String name = mode.equals("strike") ? "Wither Skull Orbital (Strike)" : "Wither Skull Orbital (Normal)";
            p.getInventory().offerOrDrop(Orbital.makeRod(UUID.randomUUID().toString(), "wither", mode, name));
            src.sendFeedback(() -> Text.literal("Gave " + name + ". Cast it, then pull it in. It breaks after one use."), false);
            return 1;
        } catch (Exception e) {
            src.sendFeedback(() -> Text.literal("Run this as a player."), false);
            return 0;
        }
    }

    private static int give(ServerCommandSource src, boolean nullMode, int count, String team, String kit) {
        try {
            Orbital.give(src.getPlayerOrThrow(), new Orbital.Opts(nullMode, count, team, kit));
            return 1;
        } catch (Exception e) {
            src.sendFeedback(() -> Text.literal("Run this as a player."), false);
            return 0;
        }
    }
}
