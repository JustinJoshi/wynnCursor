package com.wynnventory.client;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

import java.util.regex.Pattern;

/**
 * Detects when the Wynncraft account bank container is open.
 * The account bank is identified by a special Unicode character sequence in the container title.
 */
public class AccountBankDetector {
    private static final Pattern TITLE_PATTERN = Pattern.compile("\udaff\udff0\ue00f\udaff\udf68\uf000");

    private static boolean isOpen = false;
    private static int currentPage = 1;

    /**
     * Returns true if the given screen is the account bank container.
     */
    public static boolean isAccountBank(Screen screen) {
        if (screen == null) return false;
        if (!(screen instanceof AbstractContainerScreen<?> containerScreen)) return false;

        String title = containerScreen.getTitle().getString();
        boolean matches = TITLE_PATTERN.matcher(title).find();
        if (matches) {
            isOpen = true;
        }
        return matches;
    }

    /**
     * Returns true if we are in bank context: either the given screen is the bank,
     * or it is ChatScreen with the bank as parent. Used when ChatScreen is open (current
     * screen is ChatScreen but we need to read bank data).
     */
    public static boolean isInBankContext(Screen screen) {
        if (screen == null) return false;
        if (isAccountBank(screen)) return true;
        if (screen instanceof ChatScreen chatScreen) {
            var parent = chatScreen.getParent();
            return isAccountBank(parent);
        }
        return false;
    }

    /**
     * Called when the bank screen is closed.
     */
    public static void onBankClosed() {
        isOpen = false;
    }

    public static boolean isOpen() {
        return isOpen;
    }

    public static void setCurrentPage(int page) {
        currentPage = page;
    }

    public static int getCurrentPage() {
        return currentPage;
    }
}
