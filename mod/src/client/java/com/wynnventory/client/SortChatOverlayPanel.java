package com.wynnventory.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

/**
 * Renders the sort chat overlay panel (background + history).
 * Visibility is controlled by SortChatOverlay; this widget just renders when visible.
 */
public class SortChatOverlayPanel extends AbstractWidget {
    private final SortChatOverlay overlay;

    public SortChatOverlayPanel(SortChatOverlay overlay) {
        super(0, 0, 1, 1, Component.empty());
        this.overlay = overlay;
        this.visible = false;
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        if (!overlay.isVisible()) return;
        var window = Minecraft.getInstance().getWindow();
        int w = window.getGuiScaledWidth();
        int h = window.getGuiScaledHeight();
        overlay.render(graphics, w, h);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        this.defaultButtonNarrationText(output);
    }
}
