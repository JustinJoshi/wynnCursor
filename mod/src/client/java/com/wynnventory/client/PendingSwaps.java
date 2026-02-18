package com.wynnventory.client;

import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Map;

/**
 * Tracks pending swaps to execute when we return to the account bank screen.
 * Executes one click per tick to allow server round-trips (no Thread.sleep blocking).
 */
public class PendingSwaps {
    private static final Logger LOG = LoggerFactory.getLogger("Wynnventory");
    private static List<Map<String, Object>> swaps;
    private static int delayTicks = 0;
    private static int blockedTicks = 0;

    public static void set(net.minecraft.client.gui.screens.Screen parent, List<Map<String, Object>> s) {
        swaps = s;
        delayTicks = 3;
        blockedTicks = 0;
        int previewCount = Math.min(3, s != null ? s.size() : 0);
        LOG.info("Queued {} pending swaps (preview={})", s != null ? s.size() : 0, s != null ? s.subList(0, previewCount) : List.of());
    }

    public static void tick() {
        if (swaps == null || swaps.isEmpty()) return;
        if (delayTicks > 0) {
            delayTicks--;
            return;
        }

        var client = Minecraft.getInstance();
        if (!AccountBankDetector.isAccountBank(client.screen)) {
            blockedTicks++;
            if (blockedTicks % 20 == 0) {
                LOG.warn("Pending swaps blocked: account bank screen not detected for {} ticks", blockedTicks);
            }
            return;
        }
        blockedTicks = 0;

        // Execute one click per tick to allow server round-trips
        if (ItemSwapper.executeOneStep(swaps)) {
            LOG.info("Completed execution of {} swaps", swaps.size());
            swaps = null;
            ItemSwapper.clearState();
        }
    }
}
