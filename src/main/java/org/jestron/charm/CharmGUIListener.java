package org.jestron.charm;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

public class CharmGUIListener implements Listener {

    private final Charm plugin;
    private final Charm.CharmManager charmManager;
    private static final String GUI_TITLE = ChatColor.DARK_AQUA + "Charm Yonetim Paneli";

    public CharmGUIListener(Charm plugin) {
        this.plugin = plugin;
        this.charmManager = plugin.getCharmManager();
    }

    // GUI'yi acan statik metod
    public static void openMainGUI(Player player, Charm.CharmManager manager) {
        // 54 (6 sira)
        Inventory gui = Bukkit.createInventory(null, 54, GUI_TITLE);

        for (Charm.CharmData charm : manager.getAllCharms()) {
            ItemStack icon = charm.getDisplayItem().clone();
            ItemMeta meta = icon.getItemMeta();
            if (meta == null) {
                // ItemMeta olmama ihtimaline karsi (nadiren)
                meta = Bukkit.getItemFactory().getItemMeta(icon.getType());
            }

            List<String> lore = new ArrayList<>();
            lore.add(ChatColor.DARK_GRAY + "ID: " + charm.getId());
            lore.add(" ");

            if (charm.isActive()) {
                lore.add(ChatColor.GREEN + "Durum: AKTIF");
                meta.addEnchant(Enchantment.LUCK, 1, true);
                meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
            } else {
                lore.add(ChatColor.RED + "Durum: DEAKTIF");
            }

            lore.add(" ");
            lore.add(ChatColor.GOLD + "Efektler:");
            for (Charm.CharmEffect effect : charm.getEffects()) {
                String hand = (effect.getSlot() == org.bukkit.inventory.EquipmentSlot.HAND) ? "Sag El" : "Sol El";
                lore.add(ChatColor.GRAY + "- " + ChatColor.AQUA + effect.getType().getName() + " " + (effect.getAmplifier() + 1) +
                        ChatColor.GRAY + " (" + (effect.getDurationTicks()/20) + "s, " + hand + ")");
            }
            lore.add(" ");
            lore.add(ChatColor.YELLOW + "Sol Tik: " + ChatColor.WHITE + "Itemi al");
            lore.add(ChatColor.YELLOW + "Sag Tik: " + ChatColor.WHITE + "Aktif/Deaktif yap");
            lore.add(ChatColor.YELLOW + "Shift + Sol Tik: " + ChatColor.RED + "CHARM'I SIL");

            meta.setLore(lore);
            icon.setItemMeta(meta);
            gui.addItem(icon);
        }

        player.openInventory(gui);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!event.getView().getTitle().equals(GUI_TITLE)) {
            return;
        }

        // GUI icinde tiklamayi iptal et (item calinmasin)
        event.setCancelled(true);

        Player player = (Player) event.getWhoClicked();
        ItemStack clickedItem = event.getCurrentItem();

        if (clickedItem == null || clickedItem.getType() == Material.AIR || !clickedItem.hasItemMeta()) {
            return;
        }

        ItemMeta meta = clickedItem.getItemMeta();
        if (meta.getLore() == null || meta.getLore().isEmpty()) {
            return;
        }

        // Lore'dan Charm ID'sini cek
        String idLine = meta.getLore().get(0); // Ilk satir: "ID: charm_..."
        if (!idLine.startsWith(ChatColor.DARK_GRAY + "ID: ")) {
            return;
        }

        String charmId = ChatColor.stripColor(idLine).substring(4); // "ID: " kismini at
        Charm.CharmData charm = charmManager.getCharmById(charmId);
        if (charm == null) {
            player.sendMessage(ChatColor.RED + "Hata: Bu charm artik veritabaninda bulunamadi.");
            player.closeInventory();
            return;
        }

        // --- Tiklama Eylemleri ---

        if (event.getClick() == ClickType.LEFT) {
            // Sol Tik: Itemi al
            player.getInventory().addItem(charm.getDisplayItem().clone());
            player.sendMessage(ChatColor.GREEN + "Charm esyasindan 1 adet aldin.");
        }
        else if (event.getClick() == ClickType.RIGHT) {
            // Sag Tik: Aktif/Deaktif
            charmManager.toggleCharm(charmId);
            player.sendMessage(ChatColor.YELLOW + "Charm durumu guncellendi.");
            // GUI'yi yenile
            openMainGUI(player, charmManager);
        }
        else if (event.getClick() == ClickType.SHIFT_LEFT) {
            // Shift + Sol Tik: Charm'i Sil
            charmManager.deleteCharm(charmId);
            player.sendMessage(ChatColor.RED + "Charm '" + charmId + "' sistemden kalici olarak silindi.");
            // GUI'yi yenile
            openMainGUI(player, charmManager);
        }
    }
}