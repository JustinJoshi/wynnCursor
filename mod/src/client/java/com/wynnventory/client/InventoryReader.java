package com.wynnventory.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class InventoryReader {
    /**
     * Read player inventory (main + hotbar, 36 slots).
     * Slot indices 0-8 = hotbar, 9-35 = main inventory.
     */
    public static List<Map<String, Object>> getCurrentInventory() {
        var client = Minecraft.getInstance();
        if (client.player == null) return List.of();

        Inventory inv = client.player.getInventory();
        List<Map<String, Object>> result = new ArrayList<>();

        for (int i = 0; i < 36; i++) {
            ItemStack stack = inv.getItem(i);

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
