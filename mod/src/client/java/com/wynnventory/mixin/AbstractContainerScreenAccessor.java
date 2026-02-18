package com.wynnventory.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractContainerScreen.class)
public interface AbstractContainerScreenAccessor {
    @Accessor("leftPos")
    int wynnventory$getLeftPos();

    @Accessor("topPos")
    int wynnventory$getTopPos();

    @Accessor("imageWidth")
    int wynnventory$getImageWidth();

    @Accessor("imageHeight")
    int wynnventory$getImageHeight();
}
