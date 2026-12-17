package org.jestron.charm;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.SoundCategory;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Yonetim menusu. Baslik metnine degil InventoryHolder'a bakilarak taninir; sayfa degisimi ve silme onayi
 * ayni envanterin icinde cizilir, boylece tiklama olayi icinde envanter acip kapatmak gerekmez.
 */
final class CharmMenu implements InventoryHolder {

    private static final int SIZE = 54;
    private static final int PER_PAGE = 45;
    private static final int SLOT_PREVIOUS = 45;
    private static final int SLOT_INFO = 49;
    private static final int SLOT_NEXT = 53;
    private static final int SLOT_CONFIRM = 29;
    private static final int SLOT_PREVIEW = 13;
    private static final int SLOT_CANCEL = 33;

    private static final Set<CharmMenu> OPEN = new HashSet<>();

    private final Charm plugin;
    private final Inventory inventory;
    private final String[] shown = new String[PER_PAGE];
    private int page;
    private String confirming;

    private CharmMenu(Charm plugin) {
        this.plugin = plugin;
        this.inventory = Bukkit.createInventory(this, SIZE, plugin.messages().get("menu.baslik"));
    }

    static void open(Charm plugin, Player player) {
        CharmMenu menu = new CharmMenu(plugin);
        menu.render();
        if (player.openInventory(menu.inventory) != null) OPEN.add(menu);
    }

    /** Envanter bizim menumuzse onu doner. Gercek bloklarin holder'i pahali oldugundan once konuma bakilir. */
    static CharmMenu of(Inventory inventory) {
        if (inventory == null || inventory.getSize() != SIZE || inventory.getLocation() != null) return null;
        InventoryHolder holder = inventory.getHolder();
        return holder instanceof CharmMenu ? (CharmMenu) holder : null;
    }

    static void closed(CharmMenu menu) {
        OPEN.remove(menu);
    }

    /** Eklenti kapanirken acik menuler kapatilir; aksi halde icindeki esyalar korumasiz kalirdi. */
    static void closeAll() {
        for (CharmMenu menu : new ArrayList<>(OPEN)) {
            for (HumanEntity viewer : new ArrayList<>(menu.inventory.getViewers())) viewer.closeInventory();
        }
        OPEN.clear();
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    // --- Cizim ---

    private void render() {
        inventory.clear();
        CharmData target = confirming == null ? null : plugin.getCharmManager().getCharmById(confirming);
        if (target != null) {
            renderConfirm(target);
        } else {
            confirming = null;
            renderList();
        }
    }

    private void renderList() {
        Messages messages = plugin.messages();
        List<CharmData> charms = new ArrayList<>(plugin.getCharmManager().getAllCharms());
        int pages = Math.max(1, (charms.size() + PER_PAGE - 1) / PER_PAGE);
        page = Math.max(0, Math.min(page, pages - 1));

        for (int i = 0; i < PER_PAGE; i++) {
            int index = page * PER_PAGE + i;
            CharmData charm = index < charms.size() ? charms.get(index) : null;
            shown[i] = charm == null ? null : charm.getId();
            if (charm != null) inventory.setItem(i, icon(charm));
        }
        if (charms.isEmpty()) {
            inventory.setItem(22, button(Material.BARRIER, messages.get("menu.bos"), messages.list("menu.bos-aciklama")));
        }
        if (page > 0) inventory.setItem(SLOT_PREVIOUS, button(Material.ARROW, messages.get("menu.onceki"), null));
        if (page < pages - 1) inventory.setItem(SLOT_NEXT, button(Material.ARROW, messages.get("menu.sonraki"), null));
        inventory.setItem(SLOT_INFO, button(Material.BOOK,
                messages.get("menu.sayfa", "sayfa", Integer.toString(page + 1), "toplam", Integer.toString(pages)),
                messages.list("menu.sayfa-aciklama", "adet", Integer.toString(charms.size()))));
    }

    private void renderConfirm(CharmData charm) {
        Messages messages = plugin.messages();
        inventory.setItem(SLOT_PREVIEW, icon(charm));
        inventory.setItem(SLOT_CONFIRM, button(Material.LIME_WOOL, messages.get("menu.sil-onayla"), messages.list("menu.sil-onayla-aciklama")));
        inventory.setItem(SLOT_CANCEL, button(Material.RED_WOOL, messages.get("menu.sil-vazgec"), null));
    }

    private ItemStack icon(CharmData charm) {
        Messages messages = plugin.messages();
        ItemStack icon = charm.getDisplayItem();
        ItemMeta meta = icon.getItemMeta();
        if (meta == null) return icon;

        List<String> lore = meta.getLore() == null ? new ArrayList<String>() : new ArrayList<>(meta.getLore());
        for (String line : messages.list("menu.ikon", "id", charm.getId(), "durum", messages.status(charm))) {
            if (line.contains("{efektler}")) {
                for (CharmEffect effect : charm.getEffects()) lore.add(messages.effectLine("menu.ikon-efekt", effect));
            } else {
                lore.add(line);
            }
        }
        meta.setLore(lore);
        if (charm.isActive() && !meta.hasEnchants()) {
            // Sabitlerin adi 1.20.5'te degisti (DURABILITY -> UNBREAKING); anahtarla bulmak her surumde calisir.
            Enchantment glow = Enchantment.getByKey(NamespacedKey.minecraft("unbreaking"));
            if (glow != null) meta.addEnchant(glow, 1, true);
        }
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_ATTRIBUTES);
        meta.getPersistentDataContainer().remove(CharmManager.CHARM_ID_KEY);
        icon.setItemMeta(meta);
        return icon;
    }

    private static ItemStack button(Material material, String name, List<String> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(name);
            if (lore != null) meta.setLore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    // --- Tiklama ---

    void click(Player player, int slot, ClickType click) {
        if (!player.hasPermission("charm.admin")) {
            plugin.getServer().getScheduler().runTask(plugin, (Runnable) player::closeInventory);
            return;
        }
        boolean handled = confirming != null ? clickConfirm(player, slot) : clickList(player, slot, click);
        if (!handled) return;
        render();
        String sound = plugin.settings().menuSound;
        // Sound sinifi 1.21.3'te enum olmaktan cikti; metin adi her surumde calisir.
        if (!sound.isEmpty()) player.playSound(player.getLocation(), sound, SoundCategory.MASTER, 0.5f, 1f);
    }

    private boolean clickConfirm(Player player, int slot) {
        if (slot == SLOT_CONFIRM) {
            if (plugin.getCharmManager().delete(confirming)) plugin.messages().send(player, "silindi", "id", confirming);
        } else if (slot != SLOT_CANCEL) {
            return false;
        }
        confirming = null;
        return true;
    }

    private boolean clickList(Player player, int slot, ClickType click) {
        if (slot == SLOT_PREVIOUS || slot == SLOT_NEXT) {
            if (inventory.getItem(slot) == null) return false;
            page += slot == SLOT_NEXT ? 1 : -1;
            return true;
        }
        String id = slot < PER_PAGE ? shown[slot] : null;
        if (id == null) return false;
        CharmData charm = plugin.getCharmManager().getCharmById(id);
        if (charm == null) { // Menu acikken baska biri sildi.
            plugin.messages().send(player, "charm-bulunamadi", "id", id);
            return true;
        }
        switch (click) {
            case LEFT:
                ItemGiver.give(plugin, player, charm, 1);
                plugin.messages().send(player, "alindi", "miktar", "1");
                return true;
            case RIGHT:
                plugin.getCharmManager().toggle(charm);
                plugin.messages().send(player, charm.isActive() ? "aktif-edildi" : "pasif-edildi", "id", id);
                return true;
            case SHIFT_LEFT:
                confirming = id;
                return true;
            default:
                return false;
        }
    }
}
