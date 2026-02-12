package com.wynnventory.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.ClickType;

import java.util.List;
import java.util.Map;

public class ItemSwapper {
    /** Maximum sortable slot in account bank (slots 0-44; 45-53 are navigation). */
    private static final int MAX_BANK_SLOT = 44;

    /**
     * Execute swap commands for the account bank. Must be called from client thread with bank screen open.
     * Slot indices are used directly (0-44 for sortable bank slots).
     * Each swap: pick up from A, place in B (displacing B's item), pick up displaced item, place in A.
     */
    public static boolean executeSwaps(List<Map<String, Object>> swaps) {
        var client = Minecraft.getInstance();
        if (client.player == null) return false;

        var menu = client.player.containerMenu;
        if (menu == null || menu.slots.size() < 54) return false;

        for (var swap : swaps) {
            Object fromObj = swap.get("from_slot");
            Object toObj = swap.get("to_slot");
            if (!(fromObj instanceof Number) || !(toObj instanceof Number)) continue;

            int from = ((Number) fromObj).intValue();
            int to = ((Number) toObj).intValue();
            if (from < 0 || from > MAX_BANK_SLOT || to < 0 || to > MAX_BANK_SLOT) continue;

            // Three-click swap: pick up from, place in to, pick up displaced
            client.gameMode.handleInventoryMouseClick(menu.containerId, from, 0, ClickType.PICKUP, client.player);
            try { Thread.sleep(50); } catch (InterruptedException ignored) {}
            client.gameMode.handleInventoryMouseClick(menu.containerId, to, 0, ClickType.PICKUP, client.player);
            try { Thread.sleep(50); } catch (InterruptedException ignored) {}
            client.gameMode.handleInventoryMouseClick(menu.containerId, from, 0, ClickType.PICKUP, client.player);
            try { Thread.sleep(50); } catch (InterruptedException ignored) {}
        }
        return true;
    }
}
