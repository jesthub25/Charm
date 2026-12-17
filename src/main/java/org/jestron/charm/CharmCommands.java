package org.jestron.charm; // Kendi paket adinizi kullanin (org.jestron.charm)

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey; // <-- YENI IMPORT
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class CharmCommands implements TabExecutor {

    private final Charm plugin;
    private final Charm.CharmManager charmManager;

    public CharmCommands(Charm plugin) {
        this.plugin = plugin;
        this.charmManager = plugin.getCharmManager();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage(ChatColor.RED + "Bu komut sadece oyuncular tarafindan kullanilabilir.");
            return true;
        }
        Player player = (Player) sender;

        if (!player.hasPermission("charm.admin")) {
            player.sendMessage(ChatColor.RED + "Bu komutu kullanmak icin yetkiniz yok.");
            return true;
        }

        if (args.length == 0) {
            sendHelp(player);
            return true;
        }

        String subCommand = args[0].toLowerCase();
        switch (subCommand) {
            case "add":
            case "ekle":
                // /charm add <effect> <duration> <hand> [amplifier]
                return handleAddEffect(player, args);
            case "remove":
            case "kaldir":
                // /charm remove <effect_hand_combo>
                return handleRemoveEffect(player, args);
            case "gui":
                // /charm gui
                CharmGUIListener.openMainGUI(player, charmManager);
                return true;
            default:
                sendHelp(player);
                return true;
        }
    }

    private void sendHelp(Player player) {
        player.sendMessage(ChatColor.GOLD + "--- Charm Plugini Yardim ---");
        player.sendMessage(ChatColor.YELLOW + "/charm add <efekt> <sure(s)> <el> [guc]");
        player.sendMessage(ChatColor.YELLOW + "/charm remove <efekt>");
        player.sendMessage(ChatColor.YELLOW + "/charm gui");
    }

    private boolean handleAddEffect(Player player, String[] args) {
        // /charm add <1:effect> <2:duration> <3:hand> [4:amplifier]
        if (args.length < 4) {
            player.sendMessage(ChatColor.RED + "Kullanim: /charm add <efekt_adi> <sure(s)> <left|right> [guc(1'den baslar)]");
            return true;
        }

        ItemStack item = player.getInventory().getItemInMainHand();
        if (item == null || item.getType() == Material.AIR) {
            player.sendMessage(ChatColor.RED + "Efekt eklemek icin elinizde bir esya tutmalisiniz.");
            return true;
        }

        // --- EFEKT BULMA MANTIGI GUNCELLEMESI ---
        String effectName = args[1].toLowerCase();
        PotionEffectType effectType = PotionEffectType.getByName(effectName.toUpperCase()); // or

        if (effectType == null) {
            // Eger 'strength' gibi bir isimse, getByName() calismaz.
            // Modern (1.13+) NamespacedKey yontemini kullanmaliyiz.
            NamespacedKey key;
            if (effectName.contains(":")) {
                // "minecraft:strength" gibi tam bir key verildiyse
                String[] parts = effectName.split(":");
                // Eger "minecraft" degilse bile (baska bir pluginden) alir
                key = new NamespacedKey(parts[0], parts[1]);
            } else {
                // "strength" gibi duz bir isim verildiyse, "minecraft:" varsay
                key = NamespacedKey.minecraft(effectName);
            }

            // Anahtara gore efekti bul
            effectType = PotionEffectType.getByKey(key);
        }
        // --- GUNCELLEME SONU ---

        if (effectType == null) {
            player.sendMessage(ChatColor.RED + "Gecersiz efekt turu: " + args[1]);
            player.sendMessage(ChatColor.GRAY + "Ornek: 'strength' veya 'minecraft:speed'");
            return true;
        }

        // 2. Sure (3s gibi)
        int durationTicks;
        try {
            int seconds = Integer.parseInt(args[2].replace("s", ""));
            durationTicks = seconds * 20;
            if (durationTicks <= 20) durationTicks = 21; // Minimum 21 tick (1 saniyeden biraz fazla)

        } catch (NumberFormatException e) {
            player.sendMessage(ChatColor.RED + "Gecersiz sure formati. '3s' gibi bir deger girin.");
            return true;
        }

        // 3. El (left/right)
        EquipmentSlot slot;
        if (args[3].equalsIgnoreCase("left")) {
            slot = EquipmentSlot.OFF_HAND;
        } else if (args[3].equalsIgnoreCase("right")) {
            slot = EquipmentSlot.HAND;
        } else {
            player.sendMessage(ChatColor.RED + "Gecersiz el secimi. 'left' (sol) veya 'right' (sag) kullanin.");
            return true;
        }

        // 4. Guc (Opsiyonel)
        int amplifier = 0; // Guc 1 = amplifier 0
        if (args.length > 4) {
            try {
                amplifier = Integer.parseInt(args[4]) - 1; // Kullanici 1 yazinca 0 (Guc 1)
                if (amplifier < 0) amplifier = 0;
            } catch (NumberFormatException e) {
                player.sendMessage(ChatColor.RED + "Gecersiz guc degeri. 1, 2, 3 gibi bir sayi girin.");
                return true;
            }
        }

        // Efektin API'deki adini kullaniyoruz, bu sorun degil
        Charm.CharmEffect charmEffect = new Charm.CharmEffect(effectType, durationTicks, amplifier, slot);
        charmManager.addEffectToItem(item, charmEffect);

        // Kullaniciya anladigi dilde (istedigi isimle) goster
        player.sendMessage(ChatColor.GREEN + item.getType().name() + " esyasina " +
                effectName + " " + (amplifier + 1) +
                " efekti " + (slot == EquipmentSlot.HAND ? "SAG" : "SOL") + " el icin eklendi.");
        return true;
    }

    private boolean handleRemoveEffect(Player player, String[] args) {
        if (args.length < 2) {
            player.sendMessage(ChatColor.RED + "Kullanim: /charm remove <efekt>");
            player.sendMessage(ChatColor.GRAY + "(Hangi efekti kaldiracaginizi gormek icin TAB'a basin)");
            return true;
        }

        ItemStack item = player.getInventory().getItemInMainHand();
        Charm.CharmData charm = charmManager.getCharm(item);
        if (charm == null) {
            player.sendMessage(ChatColor.RED + "Elinizdeki esya bir charm degil.");
            return true;
        }

        // Gelen arguman ornegi: "STRENGTH_LEFT"
        String[] parts = args[1].split("_");
        if (parts.length < 2) {
            player.sendMessage(ChatColor.RED + "Gecersiz format. (Tab tusu ile secin)");
            return true;
        }

        String handPart = parts[parts.length - 1]; // Son kisim (LEFT veya RIGHT)
        String effectKeyName = String.join("_", Arrays.copyOf(parts, parts.length - 1)); // Geri kalan (orn: STRENGTH)

        // --- EFEKT BULMA GUNCELLEMESI ---
        // Kullanici 'STRENGTH' yazmis olabilir, bu 'INCREASE_DAMAGE' olmali
        PotionEffectType type = PotionEffectType.getByName(effectKeyName.toUpperCase());
        if (type == null) {
            // "STRENGTH" yazdiysa, "minecraft:strength" anahtarindan bul
            type = PotionEffectType.getByKey(NamespacedKey.minecraft(effectKeyName.toLowerCase()));
        }
        // --- GUNCELLEME SONU ---

        EquipmentSlot slot;

        if (handPart.equalsIgnoreCase("LEFT")) {
            slot = EquipmentSlot.OFF_HAND;
        } else if (handPart.equalsIgnoreCase("RIGHT")) {
            slot = EquipmentSlot.HAND;
        } else {
            player.sendMessage(ChatColor.RED + "Gecersiz format. (Tab tusu ile secin)");
            return true;
        }

        if (type == null) {
            player.sendMessage(ChatColor.RED + "Gecersiz efekt turu: " + effectKeyName);
            return true;
        }

        boolean removed = charmManager.removeEffectFromItem(item, type, slot);
        if (removed) {
            player.sendMessage(ChatColor.GREEN + "Efekt basariyla kaldirildi.");
        } else {
            player.sendMessage(ChatColor.RED + "Bu esyada bu efekt bulunamadi.");
        }
        return true;
    }


    // --- TAB COMPLETION (Otomatik Tamamlama) ---
    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!(sender instanceof Player)) return null;
        Player player = (Player) sender;
        List<String> completions = new ArrayList<>();
        String currentArg = args[args.length - 1].toLowerCase();

        if (args.length == 1) {
            // Ana komutlar
            completions.addAll(Arrays.asList("add", "remove", "gui", "ekle", "kaldir"));
        } else if (args.length > 1) {
            String subCommand = args[0].toLowerCase();

            // --- /CHARM ADD ---
            if (subCommand.equals("add") || subCommand.equals("ekle")) {
                if (args.length == 2) {
                    // <efekt>
                    // --- GUNCELLEME: type.getName() yerine type.getKey().getKey() ---
                    // Bu sayede "INCREASE_DAMAGE" yerine "strength" gosterilir.
                    completions.addAll(Stream.of(PotionEffectType.values())
                            .map(type -> type.getKey().getKey()) // orn: "strength", "speed"
                            .collect(Collectors.toList()));
                } else if (args.length == 3) {
                    // <sure>
                    completions.addAll(Arrays.asList("3s", "5s", "10s", "30s", "60s"));
                } else if (args.length == 4) {
                    // <el>
                    completions.addAll(Arrays.asList("left", "right"));
                } else if (args.length == 5) {
                    // [guc]
                    completions.addAll(Arrays.asList("1", "2", "3"));
                }
            }
            // --- /CHARM REMOVE ---
            else if (subCommand.equals("remove") || subCommand.equals("kaldir")) {
                if (args.length == 2) {
                    // <efekt> - Sadece o item'dakileri goster
                    ItemStack item = player.getInventory().getItemInMainHand();
                    Charm.CharmData charm = charmManager.getCharm(item);
                    if (charm != null) {
                        for (Charm.CharmEffect effect : charm.getEffects()) {
                            String hand = (effect.getSlot() == EquipmentSlot.HAND) ? "RIGHT" : "LEFT";
                            // --- GUNCELLEME: type.getName() yerine type.getKey().getKey() ---
                            // "INCREASE_DAMAGE_LEFT" yerine "STRENGTH_LEFT" gosterilir
                            String effectKey = effect.getType().getKey().getKey().toUpperCase();
                            completions.add(effectKey + "_" + hand);
                        }
                    }
                }
            }
        }

        // Kullanicinin yazdigiyla eslesenleri filtrele
        return completions.stream()
                .filter(s -> s.toLowerCase().startsWith(currentArg))
                .collect(Collectors.toList());
    }
}