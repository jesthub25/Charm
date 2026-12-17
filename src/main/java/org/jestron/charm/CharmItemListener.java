package org.jestron.charm;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;

/** Yere konulan blok charm kimligini kaybedecegi icin kazayla konulmasini engeller. */
final class CharmItemListener implements Listener {

    private final Charm plugin;

    CharmItemListener(Charm plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (!plugin.settings().preventPlace || plugin.getCharmManager().getCharm(event.getItemInHand()) == null) return;
        event.setCancelled(true);
        plugin.messages().send(event.getPlayer(), "yere-konulamaz");
    }
}
