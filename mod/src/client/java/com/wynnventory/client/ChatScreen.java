package com.wynnventory.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ChatScreen extends Screen {
    private final Screen parent;
    private EditBox input;
    private Button sendButton;
    private final List<String> chatHistory = new ArrayList<>();
    private int scrollOffset = 0;
    private volatile boolean loading = false;
    private static final int MAX_HISTORY_LINES = 20;
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "wynnventory-chat");
        t.setDaemon(true);
        return t;
    });

    public ChatScreen(Screen parent) {
        super(Component.literal("Wynnventory Sort"));
        this.parent = parent;
    }

    public Screen getParent() {
        return parent;
    }

    @Override
    protected void init() {
        super.init();

        int inputHeight = 20;
        int padding = 10;
        int inputY = height - inputHeight - padding - 30;

        input = new EditBox(font, padding, inputY, width - padding * 2 - 60, inputHeight, Component.literal(""));
        input.setMaxLength(256);
        input.setHint(Component.literal("Describe how to sort (e.g. by rarity, by type)..."));
        addRenderableWidget(input);

        sendButton = Button.builder(Component.literal("Send"), btn -> sendMessage())
            .bounds(width - padding - 55, inputY, 55, inputHeight)
            .build();
        addRenderableWidget(sendButton);

        addRenderableWidget(Button.builder(Component.literal("Close"), btn -> minecraft.setScreen(parent))
            .bounds(width / 2 - 50, height - padding - 20, 100, 20)
            .build());

        setInitialFocus(input);
    }

    @Override
    public void added() {
        super.added();
        sendToGameChat("Sort chat opened - type below and press Enter or click Send");
    }

    /** Called when user presses Enter - used by ScreenKeyboardEvents. */
    public void triggerSend() {
        sendMessage();
    }

    private void sendToGameChat(String msg) {
        var player = Minecraft.getInstance().player;
        if (player != null) {
            player.displayClientMessage(Component.literal("[Wynnventory] " + msg), false);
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
        if (slots.isEmpty() && !AccountBankDetector.isInBankContext(Minecraft.getInstance().screen)) {
            sendToGameChat("Open your account bank (ender chest on Wynncraft) first to sort.");
            loading = false;
            if (sendButton != null) sendButton.active = true;
            return;
        }

        String message = text;
        Screen self = this;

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

            Minecraft.getInstance().execute(() -> {
                sendToGameChat(finalResp.response().isEmpty() ? "(no response)" : finalResp.response());
                if (minecraft != null && minecraft.screen == self) {
                    loading = false;
                    if (sendButton != null) sendButton.active = true;

                    chatHistory.add("Assistant: " + finalResp.response());

                    if (!swaps.isEmpty() && parent != null) {
                        PendingSwaps.set(parent, swaps);
                        minecraft.setScreen(parent);
                    }

                    scrollOffset = Math.max(0, chatHistory.size() - MAX_HISTORY_LINES);
                }
            });
        });
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        // Use fill instead of renderBackground to avoid "Can only blur once per frame" crash
        // when opening from InventoryScreen (blur may already have been applied by parent/other mods)
        graphics.fill(0, 0, width, height, 0xF0101010);

        int padding = 10;
        int y = 30;

        // Title
        graphics.drawString(font, "Wynnventory Sort - Describe how to sort your account bank", padding, y, 0xFFFF55, false);
        y += font.lineHeight + 8;

        int lineHeight = font.lineHeight + 2;
        int visibleLines = Math.min(MAX_HISTORY_LINES, (height - 140) / lineHeight);

        int start = scrollOffset;
        int end = Math.min(start + visibleLines, chatHistory.size());

        for (int i = start; i < end; i++) {
            String line = chatHistory.get(i);
            if (line.length() > 120) line = line.substring(0, 117) + "...";
            int color = line.startsWith("Assistant:") && line.contains("Error") ? 0xFF5555 : 0xFFFFFF;
            graphics.drawString(font, line, padding, y + (i - start) * lineHeight, color, false);
        }

        if (loading) {
            graphics.drawString(font, "Thinking...", padding, y + (end - start) * lineHeight, 0xAAAAAA, false);
        } else if (chatHistory.isEmpty()) {
            graphics.drawString(font, "Type below and press Send. Ensure proxy is running (python main.py).", padding, y, 0xAAAAAA, false);
        }

        super.render(graphics, mouseX, mouseY, delta);
    }

}
