package org.jestron.charm;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * charms.yml okuma/yazma.
 * Art arda gelen degisiklikler tek kayitta birlestirilir, diske yazma ana thread disinda yapilir ve dosya
 * once gecici dosyaya yazilip sonra yer degistirilir; yazma sirasinda sunucu kapansa bile eski dosya bozulmaz.
 */
final class CharmStorage {

    private static final long SAVE_DELAY_TICKS = 20L;

    private final Charm plugin;
    private final File file;
    private final Object writeLock = new Object();

    private BukkitTask pending;
    private Supplier<Collection<CharmData>> pendingSource;
    private long sequence;
    private long written;

    CharmStorage(Charm plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "charms.yml");
    }

    /** @return okunan charmlar; dosya hic okunamiyorsa null */
    Map<String, CharmData> load() {
        Map<String, CharmData> result = new LinkedHashMap<>();
        if (!file.exists()) return result;

        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file);
        } catch (IOException | InvalidConfigurationException | RuntimeException e) {
            plugin.getLogger().severe("charms.yml okunamadi: " + e.getMessage());
            backup("bozuk");
            return null;
        }

        ConfigurationSection root = yaml.getConfigurationSection("charms");
        if (root == null) return result;
        boolean skipped = false;
        for (String id : root.getKeys(false)) {
            ConfigurationSection section = root.getConfigurationSection(id);
            ItemStack item = section == null ? null : section.getItemStack("item");
            if (item == null) {
                plugin.getLogger().warning("charms.yml: '" + id + "' atlandi, esyasi okunamadi.");
                skipped = true;
                continue;
            }
            List<CharmEffect> effects = new ArrayList<>();
            for (String line : section.getStringList("effects")) {
                try {
                    effects.add(CharmEffect.deserialize(line));
                } catch (IllegalArgumentException e) {
                    plugin.getLogger().warning("charms.yml: '" + id + "' icindeki '" + line + "' atlandi (" + e.getMessage() + ").");
                    skipped = true;
                }
            }
            result.put(id, new CharmData(id, item, section.getBoolean("active", true), effects));
        }
        // Atlanan satirlar bir sonraki kayitta dosyadan silinecegi icin once yedek alinir.
        if (skipped) backup("yedek");
        return result;
    }

    private void backup(String tag) {
        File target = new File(plugin.getDataFolder(),
                "charms-" + tag + "-" + new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date()) + ".yml");
        try {
            Files.copy(file.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            plugin.getLogger().warning("charms.yml yedeklendi: " + target.getName());
        } catch (IOException e) {
            plugin.getLogger().severe("charms.yml yedeklenemedi: " + e.getMessage());
        }
    }

    /** Kaydi zamanlar; bekleyen bir kayit varsa ona dahil olur. */
    void saveLater(Supplier<Collection<CharmData>> source) {
        pendingSource = source;
        if (pending != null) return;
        pending = plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            pending = null;
            pendingSource = null;
            String text = serialize(source.get());
            long order = ++sequence;
            plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> write(text, order));
        }, SAVE_DELAY_TICKS);
    }

    /** Bekleyen kayit varsa hemen ve bitene kadar bekleyerek yazar. */
    void flush() {
        if (pending == null) return;
        pending.cancel();
        pending = null;
        String text = serialize(pendingSource.get());
        pendingSource = null;
        write(text, ++sequence);
    }

    private static String serialize(Collection<CharmData> charms) {
        YamlConfiguration yaml = new YamlConfiguration();
        for (CharmData charm : charms) {
            String path = "charms." + charm.getId();
            yaml.set(path + ".item", charm.getDisplayItem());
            yaml.set(path + ".active", charm.isActive());
            List<String> lines = new ArrayList<>();
            for (CharmEffect effect : charm.getEffects()) lines.add(effect.serialize());
            yaml.set(path + ".effects", lines);
        }
        return yaml.saveToString();
    }

    private void write(String text, long order) {
        synchronized (writeLock) {
            if (order <= written) return; // Daha yeni bir kayit zaten yazildi.
            Path target = file.toPath();
            Path temp = target.resolveSibling("charms.yml.tmp");
            try {
                Files.createDirectories(target.getParent());
                Files.write(temp, text.getBytes(StandardCharsets.UTF_8));
                try {
                    Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
                }
                written = order;
            } catch (IOException e) {
                plugin.getLogger().severe("charms.yml kaydedilemedi: " + e);
            }
        }
    }
}
