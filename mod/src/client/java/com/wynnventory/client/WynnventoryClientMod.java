package com.wynnventory.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import org.lwjgl.glfw.GLFW;

public class WynnventoryClientMod implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        KeyBindings.register();
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            PendingSwaps.tick();
            KeyBindings.onClientTick(client);
        });

        ScreenEvents.BEFORE_INIT.register((client, screen, width, height) -> {
            if (screen instanceof ChatScreen) {
                ScreenKeyboardEvents.allowKeyPress(screen).register((s, context) -> {
                    int key = context.key();
                    if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                        ((ChatScreen) s).triggerSend();
                        return false;
                    }
                    return true;
                });
            } else {
                // Handle Enter for SortChatOverlay when on bank screen
                ScreenKeyboardEvents.allowKeyPress(screen).register((s, context) -> {
                    var overlay = SortChatOverlay.getCurrentOverlay();
                    if (overlay != null && overlay.isVisible()) {
                        int key = context.key();
                        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                            overlay.triggerSend();
                            return false;
                        }
                    }
                    return true;
                });
            }
        });
    }
}
