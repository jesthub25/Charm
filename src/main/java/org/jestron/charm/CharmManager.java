package org.jestron.charm;

import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Charm kayitlarini bellekte tutar; her degisiklikte kaydi zamanlar ve efekt motorunu uyarir. */
public final class CharmManager {

    /** 1.0 ile ayni anahtar: oyunculardaki eski charm esyalari calismaya devam eder. */
    @SuppressWarnings("deprecation")
    public static final NamespacedKey CHARM_ID_KEY = new NamespacedKey("charm", "charm_id");

    private final CharmStorage storage;
    private final Map<String, CharmData> charms = new LinkedHashMap<>();
    private CharmSlot[] usedSlots = new CharmSlot[0];
    private Runnable changeListener = () -> { };

    CharmManager(CharmStorage storage) {
        this.storage = storage;
    }

    void setChangeListener(Runnable listener) {
        this.changeListener = listener;
    }

    void loadInitial() {
        replaceAll(storage.load());
    }

    /** Dosya okunamazsa bellekteki kayitlar korunur ve false doner. */
    boolean reload() {
        storage.flush();
        Map<String, CharmData> loaded = storage.load();
        if (loaded == null) return false;
        replaceAll(loaded);
        return true;
    }

    private void replaceAll(Map<String, CharmData> loaded) {
        charms.clear();
        if (loaded != null) charms.putAll(loaded);
        recalculateSlots();
    }

    void close() {
        storage.flush();
    }

    // --- Okuma ---

    /** Yalnizca en az bir aktif charm'in kullandigi yerler; motor digerlerine hic bakmaz. */
    CharmSlot[] usedSlots() {
        return usedSlots;
    }

    /** Esyanin uzerindeki charm kimligi; kayit silinmis olsa bile doner. Yoksa null. */
    public String getCharmId(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        ItemMeta meta = item.getItemMeta();
        return meta == null ? null : meta.getPersistentDataContainer().get(CHARM_ID_KEY, PersistentDataType.STRING);
    }

    public CharmData getCharm(ItemStack item) {
        String id = getCharmId(item);
        return id == null ? null : charms.get(id);
    }

    public CharmData getCharmById(String id) {
        return charms.get(id);
    }

    public Collection<CharmData> getAllCharms() {
        return Collections.unmodifiableCollection(charms.values());
    }

    List<String> ids() {
        return new ArrayList<>(charms.keySet());
    }

    public int size() {
        return charms.size();
    }

    // --- Degistirme ---

    /** Efektleri esyaya ekler; esya charm degilse charm yapar. Esyanin kendisi degisir, geri envantere konmalidir. */
    CharmData addEffects(ItemStack item, Collection<CharmEffect> effects) {
        String id = getCharmId(item);
        if (id == null) {
            id = newId();
            ItemMeta meta = item.getItemMeta();
            meta.getPersistentDataContainer().set(CHARM_ID_KEY, PersistentDataType.STRING, id);
            item.setItemMeta(meta);
        }
        CharmData charm = charms.get(id);
        if (charm == null) {
            charm = new CharmData(id, item, true, Collections.<CharmEffect>emptyList());
            charms.put(id, charm);
        }
        for (CharmEffect effect : effects) charm.putEffect(effect);
        changed();
        return charm;
    }

    /** Efekt kalmazsa charm kaydi da silinir. */
    boolean removeEffects(CharmData charm, String effectKey, Set<CharmSlot> slots) {
        if (!charm.removeEffects(effectKey, slots)) return false;
        if (charm.getEffects().isEmpty()) charms.remove(charm.getId());
        changed();
        return true;
    }

    /** Yalnizca bu esyadaki charm isaretini kaldirir. */
    boolean unbind(ItemStack item) {
        if (getCharmId(item) == null) return false;
        ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer().remove(CHARM_ID_KEY);
        item.setItemMeta(meta);
        return true;
    }

    void toggle(CharmData charm) {
        charm.setActive(!charm.isActive());
        changed();
    }

    boolean delete(String id) {
        if (charms.remove(id) == null) return false;
        changed();
        return true;
    }

    private String newId() {
        String id;
        do {
            id = "charm_" + UUID.randomUUID().toString().substring(0, 8);
        } while (charms.containsKey(id));
        return id;
    }

    private void changed() {
        recalculateSlots();
        storage.saveLater(charms::values);
        changeListener.run();
    }

    private void recalculateSlots() {
        Set<CharmSlot> slots = EnumSet.noneOf(CharmSlot.class);
        for (CharmData charm : charms.values()) {
            if (!charm.isActive()) continue;
            for (CharmEffect effect : charm.getEffects()) slots.add(effect.getSlot());
        }
        usedSlots = slots.toArray(new CharmSlot[0]);
    }
}
