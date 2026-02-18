package com.wynnventory.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import com.wynnventory.client.SortChatOverlay;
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
     * Called each tick. When on account bank, toggles sort overlay. Otherwise opens ChatScreen.
     */
    public static void onClientTick(Minecraft client) {
        if (client.player == null) return;
        if (!OPEN_SORT_KEY.consumeClick()) return;

        var screen = client.screen;
        var overlay = SortChatOverlay.getOverlayForScreen(screen);
        if (overlay != null) {
            if (overlay.isVisible()) overlay.hide();
            else overlay.show();
        } else {
            client.setScreen(new ChatScreen(screen));
        }
    }
}
