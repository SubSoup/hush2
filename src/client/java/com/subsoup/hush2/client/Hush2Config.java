package com.subsoup.hush2.client;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Properties;

public final class Hush2Config {
    /** Starting strength of every effect for new users (0-100). Change if you like. */
    public static final int DEFAULT_PERCENT = 100;

    public enum Fx {
        DAMAGE("Taking damage"),
        DEATH("Death"),
        HEARTBEAT("Low-health heartbeat"),
        TOTEM("Totem of Undying"),
        FIRE("On fire"),
        POISON("Poison and wither"),
        POTIONS("Speed / slowness / haste"),
        HUNGER("Hunger and eating"),
        XP("XP pickup"),
        DROWNING("Drowning"),
        MOVEMENT("Movement rumble"),
        SNEAK("Sneaking"),
        FALLING("Falling and landing"),
        MINING("Mining rumble"),
        BREAK("Block breaking"),
        PLACE("Block placing"),
        HIT("Hitting mobs"),
        KILL("Kills"),
        BOW("Bows and crossbows"),
        PORTAL("Portals and dimensions"),
        TELEPORT("Teleporting"),
        DEPTH("Dimension and depth hum"),
        WEATHER("Rain and thunder"),
        LIGHTNING("Lightning"),
        EXPLOSION("Explosions"),
        SLEEP("Sleeping"),
        FISHING("Fishing bites"),
        ENCHANT("Enchanting table"),
        TRADE("Villager trading"),
        ITEM_BREAK("Tools and armour breaking"),
        MOB_RADAR("Hostile mob radar"),
        WARDEN("Warden"),
        BOSS("Boss fights"),
        CHAT("Chat and players joining"),
        TEASE("Random teasing");

        public final String label;
        Fx(String label) { this.label = label; }
    }

    private static final int[] values = new int[Fx.values().length];
    private static volatile int master = 100;
    private static volatile double fadeSeconds = 1.25;

    static { Arrays.fill(values, DEFAULT_PERCENT); }

    private Hush2Config() {}

    public static int get(Fx fx) { return values[fx.ordinal()]; }
    public static void set(Fx fx, int v) { values[fx.ordinal()] = Math.max(0, Math.min(100, v)); }
    public static int master() { return master; }
    public static void setMaster(int v) { master = Math.max(0, Math.min(100, v)); }
    public static double fadeSeconds() { return fadeSeconds; }
    public static void setFadeSeconds(double s) { fadeSeconds = Math.max(0.1, Math.min(10.0, s)); }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("hush2-settings.properties");
    }

    public static void load() {
        Path f = file();
        if (!Files.exists(f)) { save(); return; }
        Properties p = new Properties();
        try (var in = Files.newInputStream(f)) {
            p.load(in);
        } catch (IOException e) {
            System.out.println("[Hush2] could not read settings: " + e.getMessage());
            return;
        }
        setMaster(parseInt(p, "master", 100));
        setFadeSeconds(parseDouble(p, "fadeSeconds", 1.25));
        for (Fx fx : Fx.values()) set(fx, parseInt(p, "fx." + fx.name(), DEFAULT_PERCENT));
    }

    public static void save() {
        Properties p = new Properties();
        p.setProperty("master", String.valueOf(master));
        p.setProperty("fadeSeconds", String.valueOf(fadeSeconds));
        for (Fx fx : Fx.values()) p.setProperty("fx." + fx.name(), String.valueOf(get(fx)));
        try (var out = Files.newOutputStream(file())) {
            p.store(out, "Hush 2 settings. 0 = off, 100 = full power. Easier to change in game via Mod Menu.");
        } catch (IOException e) {
            System.out.println("[Hush2] could not save settings: " + e.getMessage());
        }
    }

    private static int parseInt(Properties p, String key, int def) {
        try { return Integer.parseInt(p.getProperty(key, String.valueOf(def)).trim()); }
        catch (NumberFormatException e) { return def; }
    }

    private static double parseDouble(Properties p, String key, double def) {
        try { return Double.parseDouble(p.getProperty(key, String.valueOf(def)).trim()); }
        catch (NumberFormatException e) { return def; }
    }
}