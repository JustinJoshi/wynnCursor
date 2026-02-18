package com.wynnventory.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Overlay panel for sort chat that stays on top of the account bank screen.
 * The bank remains visible while the user types their sort request.
 */
public class SortChatOverlay {
    private static final Logger LOG = LoggerFactory.getLogger("Wynnventory");
    /** Currently visible overlay, for keyboard handling. */
    private static SortChatOverlay currentOverlay;
    /** Overlays by screen, for KeyBindings to show overlay when Y is pressed on bank. */
    private static final java.util.Map<Screen, SortChatOverlay> overlaysByScreen = new java.util.WeakHashMap<>();

    private final AbstractContainerScreen<?> bankScreen;
    private SortChatOverlayPanel panelWidget;
    private EditBox input;
    private Button sendButton;
    private Button closeButton;
    private final List<String> chatHistory = new ArrayList<>();
    private int scrollOffset = 0;
    private volatile boolean loading = false;
    private static final int MAX_HISTORY_LINES = 8;
    private static final int PANEL_WIDTH = 320;
    private static final int PANEL_HEIGHT = 180;
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "wynnventory-chat");
        t.setDaemon(true);
        return t;
    });

    public SortChatOverlay(AbstractContainerScreen<?> bankScreen) {
        this.bankScreen = bankScreen;
    }

    public static SortChatOverlay getOverlayForScreen(Screen screen) {
        return overlaysByScreen.get(screen);
    }

    /**
     * Creates overlay widgets and registers this overlay. The caller must add each widget
     * via addRenderableWidget (e.g. from a mixin with access to the screen).
     */
    public void addToScreen(Screen screen, java.util.function.Consumer<Object> addWidget) {
        overlaysByScreen.put(screen, this);
        panelWidget = new SortChatOverlayPanel(this);

        int panelX = (screen.width - PANEL_WIDTH) / 2;
        int panelY = screen.height - PANEL_HEIGHT - 20;

        int inputHeight = 20;
        int padding = 8;
        int inputY = panelY + PANEL_HEIGHT - inputHeight - padding - 24;

        var font = Minecraft.getInstance().font;
        input = new EditBox(
            font,
            panelX + padding,
            inputY,
            PANEL_WIDTH - padding * 2 - 120,
            inputHeight,
            Component.literal("")
        );
        input.setMaxLength(256);
        input.setHint(Component.literal("Describe how to sort..."));
        input.visible = false;
        input.active = false;

        sendButton = Button.builder(Component.literal("Send"), btn -> sendMessage())
            .bounds(panelX + PANEL_WIDTH - padding - 105, inputY, 50, inputHeight)
            .build();
        sendButton.visible = false;
        sendButton.active = false;

        closeButton = Button.builder(Component.literal("Close"), btn -> hide())
            .bounds(panelX + PANEL_WIDTH - padding - 50, inputY, 45, inputHeight)
            .build();
        closeButton.visible = false;
        closeButton.active = false;

        addWidget.accept(panelWidget);
        addWidget.accept(input);
        addWidget.accept(sendButton);
        addWidget.accept(closeButton);
    }

    public void show() {
        if (panelWidget != null) panelWidget.visible = true;
        if (input != null) {
            input.visible = true;
            input.active = true;
            input.setValue("");
            input.setFocused(true);
        }
        if (sendButton != null) {
            sendButton.visible = true;
            sendButton.active = true;
        }
        if (closeButton != null) {
            closeButton.visible = true;
            closeButton.active = true;
        }
        currentOverlay = this;
        sendToGameChat("Sort chat opened – type below and press Enter or click Send");
    }

    public void hide() {
        if (currentOverlay == this) currentOverlay = null;
        if (panelWidget != null) panelWidget.visible = false;
        if (input != null) {
            input.visible = false;
            input.active = false;
            input.setFocused(false);
        }
        if (sendButton != null) {
            sendButton.visible = false;
            sendButton.active = false;
        }
        if (closeButton != null) {
            closeButton.visible = false;
            closeButton.active = false;
        }
    }

    public boolean isVisible() {
        return input != null && input.visible;
    }

    public static SortChatOverlay getCurrentOverlay() {
        return currentOverlay;
    }

    public void triggerSend() {
        sendMessage();
    }

    public void render(net.minecraft.client.gui.GuiGraphics graphics, int screenWidth, int screenHeight) {
        if (!isVisible()) return;

        int panelX = (screenWidth - PANEL_WIDTH) / 2;
        int panelY = screenHeight - PANEL_HEIGHT - 20;

        // Semi-transparent panel background
        graphics.fill(panelX, panelY, panelX + PANEL_WIDTH, panelY + PANEL_HEIGHT, 0xE0101010);
        graphics.fill(panelX, panelY, panelX + PANEL_WIDTH, panelY + 1, 0xFF555555);
        graphics.fill(panelX, panelY + PANEL_HEIGHT - 1, panelX + PANEL_WIDTH, panelY + PANEL_HEIGHT, 0xFF555555);

        var font = Minecraft.getInstance().font;
        int padding = 8;
        int y = panelY + padding + font.lineHeight;

        graphics.drawString(font, "Wynnventory Sort", panelX + padding, panelY + padding, 0xFFFF55, false);
        y += font.lineHeight + 4;

        int lineHeight = font.lineHeight + 2;
        int visibleLines = Math.min(MAX_HISTORY_LINES, (PANEL_HEIGHT - 60) / lineHeight);
        int start = scrollOffset;
        int end = Math.min(start + visibleLines, chatHistory.size());

        for (int i = start; i < end; i++) {
            String line = chatHistory.get(i);
            if (line.length() > 80) line = line.substring(0, 77) + "...";
            int color = line.startsWith("Assistant:") && line.contains("Error") ? 0xFF5555 : 0xFFFFFF;
            graphics.drawString(font, line, panelX + padding, y + (i - start) * lineHeight, color, false);
        }

        if (loading) {
            graphics.drawString(font, "Thinking...", panelX + padding, y + (end - start) * lineHeight, 0xAAAAAA, false);
        } else if (chatHistory.isEmpty()) {
            graphics.drawString(font, "Type below and press Send.", panelX + padding, y, 0xAAAAAA, false);
        }
    }

    private void sendToGameChat(String msg) {
        var mc = Minecraft.getInstance();
        var full = Component.literal("[Wynnventory] " + msg);
        // Add directly to chat component - displayClientMessage can be hidden/filtered on Wynncraft
        if (mc.gui != null) {
            mc.gui.getChat().addMessage(full);
        }
    }

    private void sendMessage() {
        String text = input != null ? input.getValue().trim() : "";
        if (text.isEmpty() || loading) return;

        sendToGameChat("Sending: " + text);
        chatHistory.add("You: " + text);
        input.setValue("");
        loading = true;
        if (sendButton != null) sendButton.active = false;

        List<Map<String, Object>> slots = AccountBankReader.getCurrentBankItems();
        long nonEmptySlots = slots.stream().filter(s -> s.get("customModelData") != null).count();
        LOG.info("Sort request captured {} slots (non-empty: {})", slots.size(), nonEmptySlots);
        if (slots.isEmpty() && !AccountBankDetector.isInBankContext(Minecraft.getInstance().screen)) {
            sendToGameChat("Open your account bank (ender chest on Wynncraft) first to sort.");
            loading = false;
            if (sendButton != null) sendButton.active = true;
            return;
        }

        String message = text;
        SortChatOverlay self = this;

        EXECUTOR.execute(() -> {
            ProxyClient.ChatResponse resp;
            try {
                resp = ProxyClient.sendMessage(message, slots, "account_bank");
            } catch (Throwable t) {
                resp = new ProxyClient.ChatResponse("Error: " + t.getMessage(), null, null, System.currentTimeMillis());
            }

            ProxyClient.ChatResponse finalResp = resp;
            List<Map<String, Object>> swaps = finalResp.filePath() != null
                ? ProxyClient.readSortResultFile(finalResp.filePath(), finalResp.requestId(), finalResp.requestSentAtEpochMs())
                : List.of();
            LOG.info("Proxy response requestId={} swapsReceived={}", finalResp.requestId(), swaps.size());

            Minecraft.getInstance().execute(() -> {
                sendToGameChat(finalResp.response().isEmpty() ? "(no response)" : finalResp.response());
                loading = false;
                if (sendButton != null) sendButton.active = true;

                chatHistory.add("Assistant: " + finalResp.response());

                if (!swaps.isEmpty()) {
                    LOG.info("Queueing {} swaps for execution", swaps.size());
                    PendingSwaps.set(bankScreen, swaps);
                    // Stay on bank screen - overlay remains visible, swaps execute on next tick
                }

                scrollOffset = Math.max(0, chatHistory.size() - MAX_HISTORY_LINES);
            });
        });
    }
}
