package org.jestron.charm;

import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Efekt adlarini surumden bagimsiz hale getirir.
 * <p>
 * 1.16'da PotionEffectType uzerinde getKey()/getByKey() yoktur, 1.20.5'te ise sabitlerin adi degismistir.
 * Bu yuzden yalnizca tum surumlerde bulunan values() ve getName() kullanilir; hem eski Bukkit adi
 * (INCREASE_DAMAGE) hem Minecraft adi (strength) taninir.
 */
final class EffectTypes {

    private static final Map<String, String> LEGACY = new HashMap<>();

    static {
        LEGACY.put("slow", "slowness");
        LEGACY.put("fast_digging", "haste");
        LEGACY.put("slow_digging", "mining_fatigue");
        LEGACY.put("increase_damage", "strength");
        LEGACY.put("heal", "instant_health");
        LEGACY.put("harm", "instant_damage");
        LEGACY.put("jump", "jump_boost");
        LEGACY.put("confusion", "nausea");
        LEGACY.put("damage_resistance", "resistance");
    }

    private static Map<String, PotionEffectType> byKey;

    private EffectTypes() {
    }

    private static Map<String, PotionEffectType> types() {
        if (byKey == null) {
            Map<String, PotionEffectType> map = new TreeMap<>();
            for (PotionEffectType type : PotionEffectType.values()) {
                if (type != null) map.put(key(type), type);
            }
            byKey = map;
        }
        return byKey;
    }

    /** Minecraft adi: "strength", "jump_boost" ... */
    static String key(PotionEffectType type) {
        return normalize(type.getName());
    }

    static PotionEffectType find(String name) {
        return types().get(normalize(name));
    }

    static List<String> keys() {
        return Collections.unmodifiableList(new ArrayList<>(types().keySet()));
    }

    static String normalize(String name) {
        String key = Text.lower(name.trim());
        if (key.startsWith("minecraft:")) key = key.substring("minecraft:".length());
        return LEGACY.getOrDefault(key, key);
    }
}
