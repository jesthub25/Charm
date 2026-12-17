package org.jestron.charm;

import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Charm efektlerini verir, yeniler ve kaldirir.
 * <p>
 * Her oyuncu icin yalnizca bizim verdigimiz efektler takip edilir; iksir, fener veya baska eklentiden gelen
 * efektlere dokunulmaz. Efekt her kontrolde degil, suresi azalinca yenilenir.
 */
final class EffectEngine implements Listener, Runnable {

    /** Bizim verdigimiz bir efekt ve altinda kalan (daha zayif) yabanci efekt. */
    private static final class Owned {
        final int amplifier;
        final int duration;
        PotionEffect underlying;
        int underlyingEnd;

        Owned(int amplifier, int duration) {
            this.amplifier = amplifier;
            this.duration = duration;
        }

        void setUnderlying(PotionEffect effect, int now) {
            underlying = effect;
            int remaining = remaining(effect);
            underlyingEnd = remaining == Integer.MAX_VALUE ? Integer.MAX_VALUE : now + remaining;
        }
    }

    private static final class State {
        final Map<PotionEffectType, Owned> owned = new HashMap<>();
        /** Aninda etkili efektler ve Sonumleme icin: bir sonraki verilebilecegi an. */
        final Map<PotionEffectType, Integer> readyAt = new HashMap<>();

        boolean isReady(PotionEffectType type, int now) {
            Integer at = readyAt.get(type);
            return at == null || now >= at;
        }
    }

    private final Charm plugin;
    private final CharmManager manager;
    private final Map<UUID, State> states = new HashMap<>();
    private final Set<UUID> pending = new HashSet<>();
    private boolean refreshAll;
    private boolean flushScheduled;
    /** Efekti biz degistirirken kendi olayimizi yok saymak icin. */
    private boolean applying;

    EffectEngine(Charm plugin, CharmManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    // --- Zamanlama ---

    @Override
    public void run() {
        if (isIdle()) return;
        for (Player player : plugin.getServer().getOnlinePlayers()) update(player);
    }

    private boolean isIdle() {
        return manager.usedSlots().length == 0 && states.isEmpty();
    }

    void requestRefreshAll() {
        refreshAll = true;
        scheduleFlush();
    }

    /** Oyuncuyu bir sonraki tickte kontrol eder; ayni tickteki istekler birlesir. */
    private void requestRefresh(Player player) {
        if (isIdle()) return;
        pending.add(player.getUniqueId());
        scheduleFlush();
    }

    private void scheduleFlush() {
        if (flushScheduled || !plugin.isEnabled()) return;
        flushScheduled = true;
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            flushScheduled = false;
            if (refreshAll) {
                refreshAll = false;
                pending.clear();
                run();
                return;
            }
            UUID[] ids = pending.toArray(new UUID[0]);
            pending.clear();
            for (UUID id : ids) {
                Player player = plugin.getServer().getPlayer(id);
                if (player != null) update(player);
            }
        });
    }

    void shutdown() {
        for (Player player : plugin.getServer().getOnlinePlayers()) releaseAll(player);
        states.clear();
    }

    // --- Cekirdek ---

    private void update(Player player) {
        Map<PotionEffectType, CharmEffect> wanted = collect(player);
        State state = states.get(player.getUniqueId());
        if (state == null) {
            if (wanted.isEmpty()) return;
            state = new State();
            states.put(player.getUniqueId(), state);
        }

        if (!state.owned.isEmpty()) {
            boolean removeNow = plugin.settings().removeOnUnhold;
            Iterator<Map.Entry<PotionEffectType, Owned>> it = state.owned.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<PotionEffectType, Owned> entry = it.next();
                CharmEffect effect = wanted.get(entry.getKey());
                if (effect != null && effect.getAmplifier() == entry.getValue().amplifier) continue;
                it.remove();
                if (effect != null || removeNow) release(player, entry.getKey(), entry.getValue());
            }
        }

        for (CharmEffect effect : wanted.values()) {
            if (effect.getType().isInstant()) pulse(player, state, effect);
            else maintain(player, state, effect);
        }

        if (state.owned.isEmpty() && wanted.isEmpty()) {
            int now = player.getTicksLived();
            state.readyAt.values().removeIf(at -> now >= at);
            if (state.readyAt.isEmpty()) states.remove(player.getUniqueId());
        }
    }

    private Map<PotionEffectType, CharmEffect> collect(Player player) {
        CharmSlot[] slots = manager.usedSlots();
        if (slots.length == 0 || player.isDead() || player.getGameMode() == GameMode.SPECTATOR) return Collections.emptyMap();
        Settings settings = plugin.settings();
        if (settings.isDisabledWorld(player.getWorld().getName())) return Collections.emptyMap();
        if (settings.requirePermission && !player.hasPermission("charm.use")) return Collections.emptyMap();

        Map<PotionEffectType, CharmEffect> wanted = null;
        PlayerInventory inventory = player.getInventory();
        for (CharmSlot slot : slots) {
            CharmData charm = manager.getCharm(slot.item(inventory));
            if (charm == null || !charm.isActive()) continue;
            for (CharmEffect effect : charm.getEffects()) {
                if (effect.getSlot() != slot) continue;
                if (wanted == null) wanted = new HashMap<>();
                wanted.merge(effect.getType(), effect, CharmEffect::stronger);
            }
        }
        return wanted == null ? Collections.<PotionEffectType, CharmEffect>emptyMap() : wanted;
    }

    /** Aninda Can, Doygunluk gibi efektler: ayarlanan sure kac saniyeyse o kadar saniyede bir kez etki eder. */
    private void pulse(Player player, State state, CharmEffect effect) {
        int now = player.getTicksLived();
        if (!state.isReady(effect.getType(), now)) return;
        state.readyAt.put(effect.getType(), now + Math.max(effect.getDurationTicks(), plugin.settings().interval));
        apply(player, effect.getType(), 1, effect.getAmplifier());
    }

    private void maintain(Player player, State state, CharmEffect effect) {
        PotionEffectType type = effect.getType();
        String key = effect.getKey();
        int amplifier = effect.getAmplifier();
        int interval = plugin.settings().interval;
        int threshold = EffectTiming.refreshThreshold(key, interval);

        PotionEffect current = player.getPotionEffect(type);
        boolean sameLevel = current != null && current.getAmplifier() == amplifier;
        if (current != null && current.getAmplifier() > amplifier) {
            state.owned.remove(type); // Daha guclu bir efekt var; bitince geri doneriz.
            return;
        }
        if (sameLevel && remaining(current) > threshold) return;

        int now = player.getTicksLived();
        int duration = EffectTiming.appliedDuration(effect.getDurationTicks(), threshold, interval);
        if (key.equals("absorption")) {
            // Kalpler bitince veya esya birakilip alininca aninda dolmasin; sure dolunca yenilensin.
            if (!state.isReady(type, now)) return;
            state.readyAt.put(type, now + duration - threshold);
        }

        int period = EffectTiming.period(key, amplifier);
        duration = sameLevel
                ? EffectTiming.renewed(remaining(current), duration, period)
                : EffectTiming.initial(duration, period);

        double health = player.getHealth();
        if (!apply(player, type, duration, amplifier)) return;

        Owned previous = state.owned.get(type);
        Owned owned = new Owned(amplifier, duration);
        if (previous != null) {
            owned.underlying = previous.underlying;
            owned.underlyingEnd = previous.underlyingEnd;
        } else if (current != null) {
            owned.setUnderlying(current, now);
        }
        state.owned.put(type, owned);

        // Bazi surumler Can Desteği yenilenirken ek kalpleri bosaltir; can eski degerine getirilir.
        if (key.equals("health_boost") && sameLevel && !player.isDead() && player.getHealth() < health) {
            restoreHealth(player, health);
        }
    }

    @SuppressWarnings("deprecation") // Attribute sinifi 1.21.3'te degisti; getMaxHealth tum surumlerde ayni.
    private static void restoreHealth(Player player, double health) {
        player.setHealth(Math.min(health, player.getMaxHealth()));
    }

    private boolean apply(Player player, PotionEffectType type, int duration, int amplifier) {
        Settings settings = plugin.settings();
        return add(player, new PotionEffect(type, duration, amplifier, settings.ambient, settings.particles, settings.icon));
    }

    private boolean add(Player player, PotionEffect effect) {
        applying = true;
        try {
            return player.addPotionEffect(effect);
        } finally {
            applying = false;
        }
    }

    /** Efekt hala bizimkiyse kaldirir ve altinda kalan iksiri kalan suresiyle geri verir. */
    private void release(Player player, PotionEffectType type, Owned owned) {
        PotionEffect current = player.getPotionEffect(type);
        if (current == null || current.getAmplifier() != owned.amplifier || remaining(current) > owned.duration) return;
        applying = true;
        try {
            player.removePotionEffect(type);
        } finally {
            applying = false;
        }
        PotionEffect under = owned.underlying;
        if (under == null) return;
        boolean infinite = owned.underlyingEnd == Integer.MAX_VALUE;
        int left = infinite ? under.getDuration() : owned.underlyingEnd - player.getTicksLived();
        if (infinite || left > 0) {
            add(player, new PotionEffect(type, left, under.getAmplifier(), under.isAmbient(), under.hasParticles(), under.hasIcon()));
        }
    }

    private void releaseAll(Player player) {
        State state = states.remove(player.getUniqueId());
        if (state == null || player.isDead()) return;
        for (Map.Entry<PotionEffectType, Owned> entry : state.owned.entrySet()) {
            release(player, entry.getKey(), entry.getValue());
        }
    }

    private static boolean overrides(PotionEffect added, PotionEffect current, Owned owned) {
        if (added.getAmplifier() != owned.amplifier) return added.getAmplifier() > owned.amplifier;
        return current == null || remaining(added) > remaining(current);
    }

    /** 1.19.4+ sonsuz efektler negatif sure dondurur. */
    private static int remaining(PotionEffect effect) {
        return effect.getDuration() < 0 ? Integer.MAX_VALUE : effect.getDuration();
    }

    // --- Olaylar ---

    /** Sut, komut, iksir veya baska eklenti bizim efektimizi degistirdiginde takibi gunceller. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPotionEffect(EntityPotionEffectEvent event) {
        if (applying || states.isEmpty() || !(event.getEntity() instanceof Player)) return;
        State state = states.get(event.getEntity().getUniqueId());
        if (state == null) return;
        Owned owned = state.owned.get(event.getModifiedType());
        if (owned == null) return;

        PotionEffect added = event.getNewEffect();
        // event.isOverride() kullanilmaz: yalnizca gorunumu (parcacik/ortam) farkli zayif bir iksirde de true doner.
        if (added == null || overrides(added, event.getOldEffect(), owned)) {
            state.owned.remove(event.getModifiedType());
            return;
        }
        // Bizimkinden zayif ama yeni bir iksir: charm birakilinca geri verilmek uzere saklanir.
        int now = event.getEntity().getTicksLived();
        PotionEffect old = owned.underlying;
        boolean better = old == null || now >= owned.underlyingEnd
                || added.getAmplifier() > old.getAmplifier()
                || added.getAmplifier() == old.getAmplifier()
                && (remaining(added) == Integer.MAX_VALUE || now + remaining(added) > owned.underlyingEnd);
        if (better) owned.setUnderlying(added, now);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHeld(PlayerItemHeldEvent event) {
        requestRefresh(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        requestRefresh(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGameMode(PlayerGameModeChangeEvent event) {
        requestRefresh(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorld(PlayerChangedWorldEvent event) {
        requestRefresh(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        requestRefresh(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRespawn(PlayerRespawnEvent event) {
        requestRefresh(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        states.remove(event.getEntity().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        pending.remove(event.getPlayer().getUniqueId());
        releaseAll(event.getPlayer());
    }
}
