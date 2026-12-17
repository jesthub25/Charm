package org.jestron.charm;

import org.bukkit.configuration.file.FileConfiguration;

import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** config.yml degerlerinin degismez, sinirlari denetlenmis kopyasi. */
final class Settings {

    final int interval;
    final boolean removeOnUnhold;
    final boolean requirePermission;
    final boolean preventPlace;
    final int maxLevel;
    final Set<String> disabledWorlds;
    final boolean particles;
    final boolean icon;
    final boolean ambient;
    final String menuSound;

    Settings(FileConfiguration c) {
        interval = clamp(c.getInt("kontrol-araligi", 20), 5, 100);
        removeOnUnhold = c.getBoolean("birakinca-kaldir", true);
        requirePermission = c.getBoolean("izin-gerekli", false);
        preventPlace = c.getBoolean("yere-koymayi-engelle", true);
        maxLevel = clamp(c.getInt("en-yuksek-seviye", 10), 1, CharmEffect.MAX_AMPLIFIER + 1);
        Set<String> worlds = new HashSet<>();
        for (String world : c.getStringList("kapali-dunyalar")) worlds.add(world.toLowerCase(Locale.ROOT));
        disabledWorlds = Collections.unmodifiableSet(worlds);
        particles = c.getBoolean("efekt-gorunumu.parcaciklar", false);
        icon = c.getBoolean("efekt-gorunumu.simge", true);
        ambient = c.getBoolean("efekt-gorunumu.ortam", true);
        String sound = c.getString("menu-sesi", "");
        menuSound = sound == null ? "" : sound.trim();
    }

    boolean isDisabledWorld(String name) {
        return !disabledWorlds.isEmpty() && disabledWorlds.contains(name.toLowerCase(Locale.ROOT));
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
