package org.jestron.charm; // Kendi paket adinizi kullanin (org.jestron.charm)

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.stream.Collectors;

public class Charm extends JavaPlugin {

    private static Charm instance;
    private CharmManager charmManager;

    public static final NamespacedKey CHARM_ID_KEY = new NamespacedKey("charm", "charm_id");

    @Override
    public void onEnable() {
        instance = this;
        this.charmManager = new CharmManager(this);

        // Komutlari ve Listener'lari kaydet
        this.getCommand("charm").setExecutor(new CharmCommands(this));
        this.getCommand("charm").setTabCompleter(new CharmCommands(this));
        Bukkit.getPluginManager().registerEvents(new CharmGUIListener(this), this);

        // Efekt yenileme gorevini baslat (saniyede 1 kez - 20 tick)
        new CharmTask().runTaskTimer(this, 0L, 20L);

        getLogger().info("Charm plugini basariyla etkinlestirildi!");
    }

    @Override
    public void onDisable() {
        if (charmManager != null) {
            charmManager.saveCharms();
        }
        getLogger().info("Charm plugini devre disi birakildi.");
    }

    public static Charm getInstance() {
        return instance;
    }

    public CharmManager getCharmManager() {
        return charmManager;
    }

    // --- Efekt Yenileme Gorevi (CharmTask) ---
    private class CharmTask extends BukkitRunnable {
        @Override
        public void run() {
            for (Player player : Bukkit.getOnlinePlayers()) {

                if (player.getGameMode() == GameMode.SPECTATOR || player.isDead()) continue;

                // Oyuncunun o an almasi gereken tum efektleri topla
                Map<PotionEffectType, CharmEffect> effectsToApply = new HashMap<>();

                // Ana el (Right)
                checkHand(player.getInventory().getItemInMainHand(), EquipmentSlot.HAND, effectsToApply);
                // Sol el (Left)
                checkHand(player.getInventory().getItemInOffHand(), EquipmentSlot.OFF_HAND, effectsToApply);

                // Efektleri uygula
                for (CharmEffect charmEffect : effectsToApply.values()) {
                    player.addPotionEffect(new PotionEffect(charmEffect.getType(), charmEffect.getDurationTicks(), charmEffect.getAmplifier(), true, false, true));
                }

                // --- Efekt Kaldirma (OPTIMIZE EDILDI) ---
                Collection<PotionEffect> activeEffects = player.getActivePotionEffects();
                if (activeEffects.isEmpty()) continue; // Uzerinde efekt yoksa kontrol etme

                for (PotionEffect activeEffect : activeEffects) {
                    PotionEffectType type = activeEffect.getType();

                    // 1. Bu efekt bizim pluginin verdigi bir efekt mi? (RAM'den aninda kontrol)
                    if (!charmManager.isCharmableEffect(type)) {
                        continue;
                    }

                    // 2. Oyuncu bu efekti bu saniye *almamasi* mi gerekiyor?
                    if (!effectsToApply.containsKey(type)) {

                        // 3. Efektin suresi, bizim RAM'den okudugumuz max sureden kisa mi?
                        // (Baska bir pluginden/komuttan 10 dakikalik guc aldiysa silmemek icin)
                        // Bu kontrol artik CPU YUKU OLUSTURMUYOR, dogrudan RAM'den okunuyor.
                        if (activeEffect.getDuration() <= charmManager.getMaxDurationForType(type)) {
                            player.removePotionEffect(type);
                        }
                    }
                }
            }
        }

        private void checkHand(ItemStack item, EquipmentSlot hand, Map<PotionEffectType, CharmEffect> effectsToApply) {
            if (item == null || item.getType() == Material.AIR) return;

            // getCharm() metodu zaten RAM'deki onbellekten (HashMap) calisir, bu hizlidir.
            CharmData charm = charmManager.getCharm(item);
            if (charm != null && charm.isActive()) {
                for (CharmEffect effect : charm.getEffects()) {
                    if (effect.getSlot() == hand) {
                        effectsToApply.merge(effect.getType(), effect, (existing, newone) ->
                                newone.getAmplifier() > existing.getAmplifier() ? newone : existing
                        );
                    }
                }
            }
        }
    }

    // --- Veri Yonetimi (CharmManager) ---
    public static class CharmManager {
        private final Charm plugin;
        private File charmsFile;
        private FileConfiguration charmsConfig;

        // RAM Cache 1: ID'ye gore tum charm verileri (Hizli erisim icin)
        private final Map<String, CharmData> charmDataMap = new HashMap<>();

        // --- OPTIMIZASYON ICIN YENI RAM CACHE'LERI ---
        // RAM Cache 2: Pluginimizin yonettigi tum efekt turleri (Hizli 'Set' kontrolu)
        private final Set<PotionEffectType> charmableEffects = new HashSet<>();
        // RAM Cache 3: Bir efekt turu icin verilebilecek en yuksek sure (Hizli 'Map' kontrolu)
        private final Map<PotionEffectType, Integer> maxDurationCache = new HashMap<>();

        public CharmManager(Charm plugin) {
            this.plugin = plugin;
            loadCharms();
        }

        public void loadCharms() {
            charmsFile = new File(plugin.getDataFolder(), "charms.yml");

            if (!charmsFile.exists()) {
                try {
                    plugin.getDataFolder().mkdirs();
                    charmsFile.createNewFile();
                    plugin.getLogger().info("Bos charms.yml dosyasi olusturuldu.");
                } catch (IOException e) {
                    plugin.getLogger().severe("charms.yml dosyasi olusturulamadi!");
                    e.printStackTrace();
                }
            }

            charmsConfig = YamlConfiguration.loadConfiguration(charmsFile);
            charmDataMap.clear();

            ConfigurationSection charmsSection = charmsConfig.getConfigurationSection("charms");
            if (charmsSection != null) {
                for (String id : charmsSection.getKeys(false)) {
                    ItemStack item = charmsSection.getItemStack(id + ".item");
                    boolean active = charmsSection.getBoolean(id + ".active", true);
                    List<String> effectStrings = charmsSection.getStringList(id + ".effects");

                    List<CharmEffect> effects = new ArrayList<>();
                    for (String s : effectStrings) {
                        try {
                            String[] parts = s.split(":");
                            PotionEffectType type = PotionEffectType.getByName(parts[0]);
                            int durationTicks = Integer.parseInt(parts[1]);
                            int amplifier = Integer.parseInt(parts[2]);
                            EquipmentSlot slot = EquipmentSlot.valueOf(parts[3]);
                            effects.add(new CharmEffect(type, durationTicks, amplifier, slot));
                        } catch (Exception e) {
                            plugin.getLogger().warning("Charms.yml'de hatali efekt formati: " + s);
                        }
                    }
                    charmDataMap.put(id, new CharmData(id, item, active, effects));
                }
            }

            // --- OPTIMIZASYON ---
            // Tum veriler yuklendikten sonra RAM onbelleklerini hesapla.
            recalculateCaches();
            plugin.getLogger().info(charmDataMap.size() + " charm ve " + charmableEffects.size() + " efekt onbellege alindi.");
        }

        public void saveCharms() {
            charmsConfig.set("charms", null); // Once temizle
            for (CharmData charm : charmDataMap.values()) {
                String id = charm.getId();
                charmsConfig.set("charms." + id + ".item", charm.getDisplayItem());
                charmsConfig.set("charms." + id + ".active", charm.isActive());
                List<String> effectStrings = charm.getEffects().stream()
                        .map(CharmEffect::serialize)
                        .collect(Collectors.toList());
                charmsConfig.set("charms." + id + ".effects", effectStrings);
            }
            try {
                charmsConfig.save(charmsFile);
            } catch (IOException e) {
                plugin.getLogger().severe("Charms.yml dosyasi kaydedilemedi!");
                e.printStackTrace();
            }
        }

        // --- OPTIMIZASYON: YENI METOD ---
        // Tum RAM onbelleklerini (CPU yoran verileri) yeniden hesaplar.
        // Bu metod sadece /charm add, remove, delete, gui-toggle gibi komutlarda 1 kez calisir.
        private void recalculateCaches() {
            charmableEffects.clear();
            maxDurationCache.clear();
            int minDuration = 21; // 1 saniye + 1 tick buffer

            for (CharmData charm : charmDataMap.values()) {
                for (CharmEffect effect : charm.getEffects()) {
                    PotionEffectType type = effect.getType();
                    charmableEffects.add(type);

                    int currentMax = maxDurationCache.getOrDefault(type, minDuration);
                    int newDuration = effect.getDurationTicks() + 1; // +1 tick buffer

                    if (newDuration > currentMax) {
                        maxDurationCache.put(type, newDuration);
                    }
                }
            }
        }

        public void addEffectToItem(ItemStack item, CharmEffect effect) {
            ItemMeta meta = item.getItemMeta();
            if (meta == null) {
                meta = Bukkit.getItemFactory().getItemMeta(item.getType());
            }
            PersistentDataContainer pdc = meta.getPersistentDataContainer();

            String id = pdc.get(CHARM_ID_KEY, PersistentDataType.STRING);
            if (id == null) {
                id = "charm_" + UUID.randomUUID().toString().split("-")[0];
                pdc.set(CHARM_ID_KEY, PersistentDataType.STRING, id);
                item.setItemMeta(meta);
            }

            CharmData charm = charmDataMap.getOrDefault(id, new CharmData(id, item.clone(), true, new ArrayList<>()));

            charm.getEffects().removeIf(e -> e.getType().equals(effect.getType()) && e.getSlot() == effect.getSlot());
            charm.getEffects().add(effect);

            charmDataMap.put(id, charm);

            // Veriyi kaydet VE RAM onbelleklerini guncelle
            saveCharms();
            recalculateCaches();
        }

        public boolean removeEffectFromItem(ItemStack item, PotionEffectType type, EquipmentSlot slot) {
            CharmData charm = getCharm(item);
            if (charm == null) return false;

            boolean removed = charm.getEffects().removeIf(e -> e.getType().equals(type) && e.getSlot() == slot);

            if (charm.getEffects().isEmpty()) {
                deleteCharm(charm.getId()); // Bu metod zaten save ve recalculate yapar
            } else {
                // Veriyi kaydet VE RAM onbelleklerini guncelle
                saveCharms();
                recalculateCaches();
            }
            return removed;
        }

        // Bu metod zaten hizli, RAM'den (HashMap) calisiyor.
        public CharmData getCharm(ItemStack item) {
            if (item == null || !item.hasItemMeta()) return null;
            String id = item.getItemMeta().getPersistentDataContainer().get(CHARM_ID_KEY, PersistentDataType.STRING);
            if (id == null) return null;
            return charmDataMap.get(id); // O(1) hizinda RAM'den okuma
        }

        public CharmData getCharmById(String id) {
            return charmDataMap.get(id); // O(1) hizinda RAM'den okuma
        }

        public Collection<CharmData> getAllCharms() {
            return Collections.unmodifiableCollection(charmDataMap.values());
        }

        public void toggleCharm(String id) {
            CharmData charm = charmDataMap.get(id);
            if (charm != null) {
                charm.setActive(!charm.isActive());
                // Kaydet (recalculate gerekmez, cunku efektler degismedi)
                saveCharms();
            }
        }

        public void deleteCharm(String id) {
            charmDataMap.remove(id);
            // Veriyi kaydet VE RAM onbelleklerini guncelle
            saveCharms();
            recalculateCaches();
        }

        // --- OPTIMIZE EDILDI ---
        // Bu metod artik RAM'deki Set'ten O(1) hizinda calisir.
        public boolean isCharmableEffect(PotionEffectType type) {
            return charmableEffects.contains(type);
        }

        // --- OPTIMIZE EDILDI ---
        // Bu metod artik RAM'deki Map'ten O(1) hizinda calisir.
        // CPU YUKU TAMAMEN KALDIRILDI.
        public int getMaxDurationForType(PotionEffectType type) {
            return maxDurationCache.getOrDefault(type, 21);
        }
    }

    // --- Charm Veri Modelleri (Degisiklik yok) ---

    public static class CharmData {
        private final String id;
        private final ItemStack displayItem;
        private boolean active;
        private final List<CharmEffect> effects;

        public CharmData(String id, ItemStack displayItem, boolean active, List<CharmEffect> effects) {
            this.id = id;
            this.displayItem = displayItem;
            this.active = active;
            this.effects = effects;
        }

        public String getId() { return id; }
        public ItemStack getDisplayItem() { return displayItem; }
        public boolean isActive() { return active; }
        public void setActive(boolean active) { this.active = active; }
        public List<CharmEffect> getEffects() { return effects; }
    }

    public static class CharmEffect {
        private final PotionEffectType type;
        private final int durationTicks;
        private final int amplifier;
        private final EquipmentSlot slot;

        public CharmEffect(PotionEffectType type, int durationTicks, int amplifier, EquipmentSlot slot) {
            this.type = type;
            this.durationTicks = durationTicks;
            this.amplifier = amplifier;
            this.slot = slot;
        }

        public PotionEffectType getType() { return type; }
        public int getDurationTicks() { return durationTicks; }
        public int getAmplifier() { return amplifier; }
        public EquipmentSlot getSlot() { return slot; }

        public String serialize() {
            return type.getName() + ":" + durationTicks + ":" + amplifier + ":" + slot.name();
        }
    }
}