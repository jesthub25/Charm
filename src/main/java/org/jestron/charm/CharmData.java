package org.jestron.charm;

import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Kayitli bir charm. Degisiklikler yalnizca CharmManager uzerinden yapilir. */
public final class CharmData {

    private final String id;
    private final ItemStack item;
    private final List<CharmEffect> effects;
    private boolean active;

    CharmData(String id, ItemStack item, boolean active, List<CharmEffect> effects) {
        this.id = id;
        this.item = item.clone();
        this.item.setAmount(1);
        this.active = active;
        this.effects = new ArrayList<>(effects);
    }

    public String getId() {
        return id;
    }

    /** Verilebilir, tek adetlik bir kopya. */
    public ItemStack getDisplayItem() {
        return item.clone();
    }

    public boolean isActive() {
        return active;
    }

    public List<CharmEffect> getEffects() {
        return Collections.unmodifiableList(effects);
    }

    void setActive(boolean active) {
        this.active = active;
    }

    void putEffect(CharmEffect effect) {
        effects.removeIf(effect::sameTarget);
        effects.add(effect);
    }

    boolean removeEffects(String key, Iterable<CharmSlot> slots) {
        boolean removed = false;
        for (CharmSlot slot : slots) removed |= effects.removeIf(e -> e.getSlot() == slot && e.getKey().equals(key));
        return removed;
    }
}
