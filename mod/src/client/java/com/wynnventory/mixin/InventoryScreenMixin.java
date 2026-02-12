package com.wynnventory.mixin;

import com.wynnventory.client.AccountBankDetector;
import com.wynnventory.client.ChatScreen;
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
        if (!AccountBankDetector.isAccountBank(screen)) return;

        AbstractContainerScreen<?> containerScreen = (AbstractContainerScreen<?>) screen;
        AbstractContainerScreenAccessor accessor = (AbstractContainerScreenAccessor) containerScreen;
        int leftPos = accessor.wynnventory$getLeftPos();
        int topPos = accessor.wynnventory$getTopPos();

        Button sortButton = Button.builder(Component.literal("Sort"), btn -> {
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (mc != null) {
                mc.setScreen(new ChatScreen(containerScreen));
            }
        }).bounds(leftPos + 150, topPos + 65, 50, 18).build();

        addRenderableWidget(sortButton);
    }
}
