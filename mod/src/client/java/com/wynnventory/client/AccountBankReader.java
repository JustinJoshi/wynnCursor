package com.wynnventory.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads items from the account bank container.
 * The bank is a 54-slot (6-row) container. Slots 0-44 are sortable item slots;
 * slots 45-53 are the navigation row (prev/next page) and are excluded.
 */
public class AccountBankReader {
    /** Maximum sortable slot index (0-44 for 5 rows of 9). Slots 45-53 are navigation. */
    private static final int MAX_SORTABLE_SLOT = 44;
    private static final int CONTAINER_SIZE = 54;

    /**
     * Read items from the account bank container. Only returns sortable slots (0-44).
     * Returns empty list if bank is not open or container is invalid.
     */
    public static List<Map<String, Object>> getCurrentBankItems() {
        var client = Minecraft.getInstance();
        if (client.player == null || client.screen == null) return List.of();
        // Use isInBankContext so we can read when ChatScreen is open (parent is bank)
        if (!AccountBankDetector.isInBankContext(client.screen)) return List.of();

        var menu = client.player.containerMenu;
        if (menu == null || menu.slots.size() < CONTAINER_SIZE) return List.of();

        List<Map<String, Object>> result = new ArrayList<>();

        for (int i = 0; i <= MAX_SORTABLE_SLOT; i++) {
            Slot slot = menu.slots.get(i);
            ItemStack stack = slot.getItem();

            Map<String, Object> slotData = new HashMap<>();
            slotData.put("index", i);
            slotData.put("count", stack.getCount());

            if (stack.isEmpty()) {
                slotData.put("minecraftId", "minecraft:air");
                slotData.put("customModelData", null);
                slotData.put("displayName", null);
            } else {
                slotData.put("minecraftId", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
                slotData.put("displayName", stack.getHoverName().getString());

                var cmd = stack.getComponents().get(DataComponents.CUSTOM_MODEL_DATA);
                if (cmd != null && !cmd.floats().isEmpty()) {
                    slotData.put("customModelData", cmd.floats().get(0).intValue());
                } else {
                    slotData.put("customModelData", null);
                }
            }
            result.add(slotData);
        }
        return result;
    }
}
