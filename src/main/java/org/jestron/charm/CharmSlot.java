package org.jestron.charm;

import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** Charm'in etki ettigi yer. Adlar EquipmentSlot ile aynidir; 1.0 kayitlari degismeden okunur. */
public enum CharmSlot {

    HAND("sag", "right") {
        @Override
        ItemStack item(PlayerInventory inventory) {
            return inventory.getItemInMainHand();
        }
    },
    OFF_HAND("sol", "left") {
        @Override
        ItemStack item(PlayerInventory inventory) {
            return inventory.getItemInOffHand();
        }
    },
    HEAD("kask", "helmet") {
        @Override
        ItemStack item(PlayerInventory inventory) {
            return inventory.getHelmet();
        }
    },
    CHEST("gogus", "chestplate") {
        @Override
        ItemStack item(PlayerInventory inventory) {
            return inventory.getChestplate();
        }
    },
    LEGS("pantolon", "leggings") {
        @Override
        ItemStack item(PlayerInventory inventory) {
            return inventory.getLeggings();
        }
    },
    FEET("bot", "boots") {
        @Override
        ItemStack item(PlayerInventory inventory) {
            return inventory.getBoots();
        }
    };

    static final List<String> SUGGESTIONS = Collections.unmodifiableList(
            Arrays.asList("sag", "sol", "iki", "kask", "gogus", "pantolon", "bot"));

    private final String turkish;
    private final String english;

    CharmSlot(String turkish, String english) {
        this.turkish = turkish;
        this.english = english;
    }

    abstract ItemStack item(PlayerInventory inventory);

    String turkish() {
        return turkish;
    }

    /** "sag", "SAĞ", "right", "iki", "both" ... Taninmazsa bos kume doner. */
    static Set<CharmSlot> parse(String input) {
        String name = Text.fold(input);
        if (name.equals("iki") || name.equals("both")) return EnumSet.of(HAND, OFF_HAND);
        for (CharmSlot slot : values()) {
            if (name.equals(slot.turkish) || name.equals(slot.english)) return EnumSet.of(slot);
        }
        return EnumSet.noneOf(CharmSlot.class);
    }
}
