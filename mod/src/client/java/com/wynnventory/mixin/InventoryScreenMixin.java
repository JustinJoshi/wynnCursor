package com.wynnventory.mixin;

import com.wynnventory.client.AccountBankDetector;
import com.wynnventory.client.SortChatOverlay;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
public class InventoryScreenMixin {

    @Shadow
    protected <T extends net.minecraft.client.gui.components.events.GuiEventListener & net.minecraft.client.gui.components.Renderable & net.minecraft.client.gui.narration.NarratableEntry> T addRenderableWidget(T widget) {
        return null;
    }

    @Inject(method = "init", at = @At("RETURN"))
    private void wynnventory$addSortButton(CallbackInfo ci) {
        Screen screen = (Screen) (Object) this;
        if (!(screen instanceof AbstractContainerScreen<?> containerScreen)) return;

        boolean isBank = AccountBankDetector.isAccountBank(screen);
        if (AccountBankDetector.isLikelyBankContainer(containerScreen)) {
            AccountBankDetector.logBankDebug(containerScreen, isBank);
        }
        if (!isBank) return;

        SortChatOverlay overlay = new SortChatOverlay(containerScreen);
        overlay.addToScreen(screen, w -> addRenderableWidget((net.minecraft.client.gui.components.events.GuiEventListener & net.minecraft.client.gui.components.Renderable & net.minecraft.client.gui.narration.NarratableEntry) w));

        AbstractContainerScreenAccessor accessor = (AbstractContainerScreenAccessor) containerScreen;
        int leftPos = accessor.wynnventory$getLeftPos();
        int topPos = accessor.wynnventory$getTopPos();
        int imageWidth = accessor.wynnventory$getImageWidth();

        // Halfway between container right edge and screen right, then a bit more right for safety
        int containerRight = leftPos + imageWidth - 55;
        int screenRight = net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScaledWidth() - 60;
        int btnX = containerRight + (screenRight - containerRight) / 2 + 15;
        int btnY = topPos - 22;

        Button sortButton = Button.builder(Component.literal("Sort"), btn -> {
            if (overlay.isVisible()) {
                overlay.hide();
            } else {
                overlay.show();
            }
        }).bounds(btnX, btnY, 50, 18).build();

        addRenderableWidget(sortButton);
    }
}
