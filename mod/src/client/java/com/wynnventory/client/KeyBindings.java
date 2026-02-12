package com.wynnventory.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import org.lwjgl.glfw.GLFW;

public class KeyBindings {
    public static KeyMapping OPEN_SORT_KEY;

    public static void register() {
        OPEN_SORT_KEY = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.wynnventory.open_sort",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_Y,
            KeyMapping.Category.MISC
        ));
    }

    /**
     * Called each tick. Opens ChatScreen when the keybind is pressed.
     * Works from inventory screen (E) or from ingame - press Y to open sort chat.
     */
    public static void onClientTick(Minecraft client) {
        if (client.player == null) return;
        if (!OPEN_SORT_KEY.consumeClick()) return;

        var parent = client.screen;
        client.setScreen(new ChatScreen(parent));
    }
}
