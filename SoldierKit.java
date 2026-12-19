package com.example.nullarmy;

import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.*;

/** Configurable kit for normal null soldiers. Saved in config/vexbotplus-soldierkit.txt */
public class SoldierKit {
    private static volatile String code = "";
    private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("vexbotplus-soldierkit.txt"); }

    public static String get() { return code; }

    public static void set(String c) {
        code = c == null ? "" : c.strip();
        try { Files.writeString(file(), code); } catch (Exception e) { System.err.println("[VexbotPlus] could not save soldier kit: " + e); }
    }

    public static void load() {
        try {
            Path old = FabricLoader.getInstance().getConfigDir().resolve("vexbotuuedition-soldierkit.txt");
            if (Files.exists(file())) code = Files.readString(file()).strip();
            else if (Files.exists(old)) code = Files.readString(old).strip();
        } catch (Exception ignored) {}
    }
}
