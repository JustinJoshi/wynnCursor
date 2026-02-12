package com.wynnventory.client;

import net.minecraft.client.Minecraft;

import java.util.List;
import java.util.Map;

/**
 * Tracks pending swaps to execute when we return to the account bank screen.
 * Checked each tick from ClientTickEvents.
 */
public class PendingSwaps {
    private static List<Map<String, Object>> swaps;
    private static int delayTicks = 0;

    public static void set(net.minecraft.client.gui.screens.Screen parent, List<Map<String, Object>> s) {
        swaps = s;
        delayTicks = 3;
    }

    public static void tick() {
        if (swaps == null || swaps.isEmpty()) return;
        if (delayTicks > 0) {
            delayTicks--;
            return;
        }

        var client = Minecraft.getInstance();
        if (AccountBankDetector.isAccountBank(client.screen)) {
            ItemSwapper.executeSwaps(swaps);
            swaps = null;
        }
    }
}
