package org.jestron.charm;

import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** /charm komutu. Her alt komutun Turkce ve Ingilizce adi vardir. */
final class CharmCommand implements TabExecutor {

    private static final int LIST_PAGE_SIZE = 10;
    private static final int MAX_GIVE = 640;
    private static final List<String> SUB_COMMANDS = Collections.unmodifiableList(Arrays.asList(
            "ekle", "kaldir", "bilgi", "temizle", "menu", "liste", "ver", "durum", "sil", "yenile", "yardim"));

    private final Charm plugin;
    private final CharmManager manager;

    CharmCommand(Charm plugin) {
        this.plugin = plugin;
        this.manager = plugin.getCharmManager();
    }

    private Messages msg() {
        return plugin.messages();
    }

    /** Ingilizce ve 1.0'daki adlari tek ada indirger. */
    private static String canonical(String name) {
        switch (Text.fold(name)) {
            case "add": case "ekle": return "ekle";
            case "remove": case "kaldir": return "kaldir";
            case "info": case "bilgi": return "bilgi";
            case "clear": case "temizle": return "temizle";
            case "gui": case "menu": return "menu";
            case "list": case "liste": return "liste";
            case "give": case "ver": return "ver";
            case "toggle": case "durum": return "durum";
            case "delete": case "sil": return "sil";
            case "reload": case "yenile": return "yenile";
            default: return "yardim";
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("charm.admin")) {
            msg().send(sender, "yetki-yok");
            return true;
        }
        switch (args.length == 0 ? "yardim" : canonical(args[0])) {
            case "ekle": add(sender, args); break;
            case "kaldir": remove(sender, args); break;
            case "bilgi": info(sender); break;
            case "temizle": unbind(sender); break;
            case "menu": menu(sender); break;
            case "liste": list(sender, args); break;
            case "ver": give(sender, args); break;
            case "durum": toggle(sender, args); break;
            case "sil": delete(sender, args); break;
            case "yenile": reload(sender); break;
            default: for (String line : msg().list("yardim")) sender.sendMessage(line);
        }
        return true;
    }

    // --- Eldeki esya ---

    private void add(CommandSender sender, String[] args) {
        Player player = player(sender);
        if (player == null) return;
        if (args.length < 4) {
            usage(sender, "/charm ekle <efekt> <süre> <yer> [seviye]");
            return;
        }
        ItemStack item = held(player);
        if (item == null) return;

        PotionEffectType type = EffectTypes.find(args[1]);
        if (type == null) {
            msg().send(sender, "gecersiz-efekt", "deger", args[1]);
            return;
        }
        int seconds = Text.parseSeconds(args[2]);
        if (seconds < 0) {
            msg().send(sender, "gecersiz-sure", "deger", args[2]);
            return;
        }
        Set<CharmSlot> slots = CharmSlot.parse(args[3]);
        if (slots.isEmpty()) {
            msg().send(sender, "gecersiz-el", "deger", args[3]);
            return;
        }
        int level = 1;
        if (args.length > 4) {
            int max = plugin.settings().maxLevel;
            level = Text.parseInt(args[4], 1, max);
            if (level < 0) {
                msg().send(sender, "gecersiz-seviye", "deger", args[4], "max", Integer.toString(max));
                return;
            }
        }

        List<CharmEffect> effects = new ArrayList<>();
        for (CharmSlot slot : slots) effects.add(new CharmEffect(type, seconds * 20, level - 1, slot));
        manager.addEffects(item, effects);
        player.getInventory().setItemInMainHand(item);
        for (CharmEffect effect : effects) sendLine(sender, "efekt-eklendi", effect);
    }

    private void remove(CommandSender sender, String[] args) {
        Player player = player(sender);
        if (player == null) return;
        if (args.length < 2) {
            usage(sender, "/charm kaldir <efekt> [yer]");
            return;
        }
        CharmData charm = heldCharm(player);
        if (charm == null) return;

        String name = args[1];
        Set<CharmSlot> slots = EnumSet.allOf(CharmSlot.class);
        if (args.length > 2) {
            slots = CharmSlot.parse(args[2]);
            if (slots.isEmpty()) {
                msg().send(sender, "gecersiz-el", "deger", args[2]);
                return;
            }
        } else if (EffectTypes.find(name) == null) {
            // 1.0 bicimi: STRENGTH_LEFT
            int split = name.lastIndexOf('_');
            Set<CharmSlot> suffix = split < 0 ? Collections.<CharmSlot>emptySet() : CharmSlot.parse(name.substring(split + 1));
            if (!suffix.isEmpty()) {
                slots = suffix;
                name = name.substring(0, split);
            }
        }
        PotionEffectType type = EffectTypes.find(name);
        if (type == null) {
            msg().send(sender, "gecersiz-efekt", "deger", name);
            return;
        }

        String key = EffectTypes.key(type);
        List<CharmEffect> matching = new ArrayList<>();
        for (CharmEffect effect : charm.getEffects()) {
            if (effect.getKey().equals(key) && slots.contains(effect.getSlot())) matching.add(effect);
        }
        if (!manager.removeEffects(charm, key, slots)) {
            msg().send(sender, "efekt-yok");
            return;
        }
        for (CharmEffect effect : matching) sendLine(sender, "efekt-kaldirildi", effect);
        if (charm.getEffects().isEmpty()) {
            ItemStack item = player.getInventory().getItemInMainHand();
            if (manager.unbind(item)) player.getInventory().setItemInMainHand(item);
            msg().send(sender, "charm-bosaldi");
        }
    }

    private void info(CommandSender sender) {
        Player player = player(sender);
        if (player == null) return;
        CharmData charm = heldCharm(player);
        if (charm == null) return;
        msg().sendPlain(sender, "bilgi-baslik", "id", charm.getId(), "durum", msg().status(charm));
        for (CharmEffect effect : charm.getEffects()) sender.sendMessage(msg().effectLine("bilgi-satir", effect));
    }

    private void unbind(CommandSender sender) {
        Player player = player(sender);
        if (player == null) return;
        ItemStack item = held(player);
        if (item == null) return;
        if (!manager.unbind(item)) {
            msg().send(sender, "charm-degil");
            return;
        }
        player.getInventory().setItemInMainHand(item);
        plugin.refreshEffects();
        msg().send(sender, "temizlendi");
    }

    // --- Yonetim ---

    private void menu(CommandSender sender) {
        Player player = player(sender);
        if (player != null) CharmMenu.open(plugin, player);
    }

    private void list(CommandSender sender, String[] args) {
        List<CharmData> charms = new ArrayList<>(manager.getAllCharms());
        if (charms.isEmpty()) {
            msg().send(sender, "liste-bos");
            return;
        }
        int pages = (charms.size() + LIST_PAGE_SIZE - 1) / LIST_PAGE_SIZE;
        int page = args.length > 1 ? Text.parseInt(args[1], 1, Integer.MAX_VALUE) : 1;
        page = Math.max(1, Math.min(page, pages));
        msg().sendPlain(sender, "liste-baslik", "sayfa", Integer.toString(page), "toplam", Integer.toString(pages));
        int end = Math.min(charms.size(), page * LIST_PAGE_SIZE);
        for (int i = (page - 1) * LIST_PAGE_SIZE; i < end; i++) {
            CharmData charm = charms.get(i);
            msg().sendPlain(sender, "liste-satir", "id", charm.getId(),
                    "esya", Text.lower(charm.getDisplayItem().getType().name()),
                    "durum", msg().status(charm),
                    "adet", Integer.toString(charm.getEffects().size()));
        }
    }

    private void give(CommandSender sender, String[] args) {
        if (args.length < 3) {
            usage(sender, "/charm ver <oyuncu> <id> [miktar]");
            return;
        }
        Player target = plugin.getServer().getPlayerExact(args[1]);
        if (target == null) {
            msg().send(sender, "oyuncu-bulunamadi", "oyuncu", args[1]);
            return;
        }
        CharmData charm = byId(sender, args[2]);
        if (charm == null) return;
        int amount = args.length > 3 ? Text.parseInt(args[3], 1, MAX_GIVE) : 1;
        if (amount < 0) {
            msg().send(sender, "gecersiz-miktar", "deger", args[3], "max", Integer.toString(MAX_GIVE));
            return;
        }
        ItemGiver.give(plugin, target, charm, amount);
        msg().send(sender, "verildi", "oyuncu", target.getName(), "miktar", Integer.toString(amount), "id", charm.getId());
        if (sender != target) msg().send(target, "alindi", "miktar", Integer.toString(amount));
    }

    private void toggle(CommandSender sender, String[] args) {
        if (args.length < 2) {
            usage(sender, "/charm durum <id>");
            return;
        }
        CharmData charm = byId(sender, args[1]);
        if (charm == null) return;
        manager.toggle(charm);
        msg().send(sender, charm.isActive() ? "aktif-edildi" : "pasif-edildi", "id", charm.getId());
    }

    private void delete(CommandSender sender, String[] args) {
        if (args.length < 2) {
            usage(sender, "/charm sil <id>");
            return;
        }
        CharmData charm = byId(sender, args[1]);
        if (charm != null && manager.delete(charm.getId())) msg().send(sender, "silindi", "id", charm.getId());
    }

    private void reload(CommandSender sender) {
        if (plugin.reloadAll()) msg().send(sender, "yenilendi", "adet", Integer.toString(manager.size()));
        else msg().send(sender, "yenileme-hatasi");
    }

    // --- Ortak ---

    private Player player(CommandSender sender) {
        if (sender instanceof Player) return (Player) sender;
        msg().send(sender, "sadece-oyuncu");
        return null;
    }

    private ItemStack held(Player player) {
        ItemStack item = player.getInventory().getItemInMainHand();
        if (item != null && item.getType() != Material.AIR) return item;
        msg().send(player, "elin-bos");
        return null;
    }

    private CharmData heldCharm(Player player) {
        CharmData charm = manager.getCharm(player.getInventory().getItemInMainHand());
        if (charm == null) msg().send(player, "charm-degil");
        return charm;
    }

    private CharmData byId(CommandSender sender, String id) {
        CharmData charm = manager.getCharmById(id);
        if (charm == null) msg().send(sender, "charm-bulunamadi", "id", id);
        return charm;
    }

    private void sendLine(CommandSender to, String key, CharmEffect effect) {
        msg().send(to, key,
                "efekt", msg().effectName(effect),
                "seviye", Integer.toString(effect.getAmplifier() + 1),
                "sure", Text.formatTicks(effect.getDurationTicks()),
                "yer", msg().slotName(effect.getSlot()));
    }

    private void usage(CommandSender sender, String usage) {
        msg().send(sender, "kullanim", "kullanim", usage);
    }

    // --- Otomatik tamamlama ---

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("charm.admin")) return Collections.emptyList();
        String typed = Text.fold(args[args.length - 1]);
        List<String> out = new ArrayList<>();
        for (String option : options(sender, args)) {
            if (Text.fold(option).startsWith(typed)) out.add(option);
        }
        return out;
    }

    private List<String> options(CommandSender sender, String[] args) {
        if (args.length == 1) return SUB_COMMANDS;
        switch (canonical(args[0])) {
            case "ekle":
                switch (args.length) {
                    case 2: return EffectTypes.keys();
                    case 3: return Arrays.asList("3s", "5s", "10s", "30s", "1m");
                    case 4: return CharmSlot.SUGGESTIONS;
                    case 5: return Arrays.asList("1", "2", "3");
                    default: return Collections.emptyList();
                }
            case "kaldir":
                return sender instanceof Player ? heldEffects((Player) sender, args) : Collections.<String>emptyList();
            case "ver":
                if (args.length == 2) {
                    List<String> names = new ArrayList<>();
                    for (Player online : plugin.getServer().getOnlinePlayers()) names.add(online.getName());
                    return names;
                }
                if (args.length == 3) return manager.ids();
                return args.length == 4 ? Arrays.asList("1", "16", "64") : Collections.<String>emptyList();
            case "durum":
            case "sil":
                return args.length == 2 ? manager.ids() : Collections.<String>emptyList();
            default:
                return Collections.emptyList();
        }
    }

    private List<String> heldEffects(Player player, String[] args) {
        CharmData charm = manager.getCharm(player.getInventory().getItemInMainHand());
        if (charm == null || args.length > 3) return Collections.emptyList();
        List<String> out = new ArrayList<>();
        String key = EffectTypes.normalize(args[1]);
        for (CharmEffect effect : charm.getEffects()) {
            if (args.length == 2) {
                if (!out.contains(effect.getKey())) out.add(effect.getKey());
            } else if (effect.getKey().equals(key)) {
                out.add(effect.getSlot().turkish());
            }
        }
        return out;
    }
}
