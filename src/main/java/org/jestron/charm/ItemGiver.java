package org.jestron.charm;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Esya verme: envantere sigmayan kisim kaybolmaz, oyuncunun onune dusurulur. */
final class ItemGiver {

    private ItemGiver() {
    }

    static void give(Charm plugin, Player player, CharmData charm, int amount) {
        ItemStack item = charm.getDisplayItem();
        int maxStack = Math.max(1, item.getMaxStackSize());
        boolean dropped = false;
        for (int left = amount; left > 0; left -= maxStack) {
            ItemStack stack = item.clone();
            stack.setAmount(Math.min(left, maxStack));
            for (ItemStack rest : player.getInventory().addItem(stack).values()) {
                player.getWorld().dropItem(player.getLocation(), rest);
                dropped = true;
            }
        }
        if (dropped) plugin.messages().send(player, "envanter-dolu");
    }
}
