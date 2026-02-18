package com.wynnventory.client;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.regex.Pattern;

/**
 * Detects when the Wynncraft account bank container is open.
 * The account bank is identified by a special Unicode character sequence in the container title.
 */
public class AccountBankDetector {
    private static final Logger LOG = LoggerFactory.getLogger("Wynnventory");

    /** Unicode sequence from Wynncraft server - use quote for literal match */
    private static final String TITLE_SEQUENCE = "\udaff\udff0\ue00f\udaff\udf68\uf000";
    private static final Pattern TITLE_PATTERN = Pattern.compile(Pattern.quote(TITLE_SEQUENCE));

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

        // Debug: log container screens (helps diagnose detection issues)
        if (LOG.isDebugEnabled()) {
            String titlePreview = title.length() > 50 ? title.substring(0, 47) + "..." : title;
            String titleHex = title.isEmpty() ? "(empty)" : toHexPreview(title);
            LOG.debug("Container screen: class={} titleLen={} titleHex={} match={}",
                screen.getClass().getName(), title.length(), titleHex, matches);
        }

        if (matches) {
            isOpen = true;
        }
        return matches;
    }

    private static String toHexPreview(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(s.length(), 12); i++) {
            sb.append(String.format("%04x ", (int) s.charAt(i)));
        }
        return sb.toString().trim();
    }

    /**
     * True if this looks like a bank container (54 slots = 6 rows).
     */
    public static boolean isLikelyBankContainer(AbstractContainerScreen<?> screen) {
        try {
            var menu = screen.getMenu();
            return menu != null && menu.slots.size() >= 54;
        } catch (Exception e) {
            return false;
        }
    }

    /** Set to true to show debug messages in chat when opening containers. */
    public static boolean DEBUG_CHAT = false;

    /**
     * Debug: log to chat when we see a bank-sized container. Helps diagnose detection.
     */
    public static void logBankDebug(AbstractContainerScreen<?> screen, boolean matched) {
        if (!DEBUG_CHAT) return;
        var player = net.minecraft.client.Minecraft.getInstance().player;
        if (player == null) return;

        String title = screen.getTitle().getString();
        String titleHex = toHexPreview(title);
        String msg = String.format("[Wynnventory] Bank(54): class=%s match=%s titleHex=%s",
            screen.getClass().getSimpleName(), matched, titleHex);
        player.displayClientMessage(net.minecraft.network.chat.Component.literal(msg), false);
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
