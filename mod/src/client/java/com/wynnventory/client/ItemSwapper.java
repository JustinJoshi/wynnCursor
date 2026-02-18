package com.wynnventory.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.ClickType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Map;

public class ItemSwapper {
    private static final Logger LOG = LoggerFactory.getLogger("Wynnventory");
    /** Maximum sortable slot in account bank (slots 0-44; 45-53 are navigation). */
    private static final int MAX_BANK_SLOT = 44;
    /** Delay between completed swaps to avoid server-side inventory desync/rejection. */
    private static final int INTER_SWAP_DELAY_TICKS = 2;

    /** State for incremental execution (one click per tick). */
    private static int swapIndex = 0;
    private static int clickPhase = 0;
    private static int currentFrom = -1;
    private static int currentTo = -1;
    private static int interSwapDelayTicks = 0;

    /**
     * Execute one step of the swap sequence. Called each tick from PendingSwaps.
     * Each swap needs 3 clicks; we do one click per tick so the client can process server responses.
     * @return true when all swaps are complete
     */
    public static boolean executeOneStep(List<Map<String, Object>> swaps) {
        var client = Minecraft.getInstance();
        if (client.player == null) return true;
        if (client.gameMode == null) return true;

        var menu = client.player.containerMenu;
        if (menu == null || menu.slots.size() < 54) return true;
        if (interSwapDelayTicks > 0) {
            interSwapDelayTicks--;
            return false;
        }

        // Start next swap if needed
        if (clickPhase == 0 && swapIndex < swaps.size()) {
            var swap = swaps.get(swapIndex);
            Object fromObj = swap.get("from_slot");
            Object toObj = swap.get("to_slot");
            if (!(fromObj instanceof Number) || !(toObj instanceof Number)) {
                LOG.warn("Skipping invalid swap at index {}: from_slot={} to_slot={}", swapIndex, fromObj, toObj);
                swapIndex++;
                return false;
            }
            int from = ((Number) fromObj).intValue();
            int to = ((Number) toObj).intValue();
            if (from < 0 || from > MAX_BANK_SLOT || to < 0 || to > MAX_BANK_SLOT) {
                LOG.warn("Skipping out-of-range swap at index {}: from_slot={} to_slot={}", swapIndex, from, to);
                swapIndex++;
                return false;
            }
            currentFrom = from;
            currentTo = to;
            LOG.info("Starting swap {}/{}: {} <-> {}", swapIndex + 1, swaps.size(), currentFrom, currentTo);
        }

        int slotToClick = -1;
        if (clickPhase == 0) {
            slotToClick = currentFrom;  // Pick up from A
        } else if (clickPhase == 1) {
            slotToClick = currentTo;     // Place in B, pick up B's item
        } else if (clickPhase == 2) {
            slotToClick = currentFrom;  // Place displaced item in A
        }

        if (slotToClick >= 0) {
            String itemName = menu.slots.get(slotToClick).getItem().getHoverName().getString();
            LOG.debug("Swap click phase={} slot={} item={}", clickPhase, slotToClick, itemName);
            client.gameMode.handleInventoryMouseClick(menu.containerId, slotToClick, 0, ClickType.PICKUP, client.player);
        }

        clickPhase++;
        if (clickPhase >= 3) {
            clickPhase = 0;
            swapIndex++;
            if (swapIndex < swaps.size()) {
                interSwapDelayTicks = INTER_SWAP_DELAY_TICKS;
            }
        }
        return swapIndex >= swaps.size() && clickPhase == 0;
    }

    /** Clear state (called when all swaps done). */
    public static void clearState() {
        swapIndex = 0;
        clickPhase = 0;
        currentFrom = -1;
        currentTo = -1;
        interSwapDelayTicks = 0;
    }
}
