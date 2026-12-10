package net.runelite.client.plugins.microbot.KSPGELooter;

import java.awt.event.KeyEvent;
import net.runelite.api.coords.LocalPoint;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.util.camera.Rs2Camera;
import net.runelite.client.plugins.microbot.api.tileitem.models.Rs2TileItemModel;
import net.runelite.client.plugins.microbot.util.keyboard.Rs2Keyboard;

import static net.runelite.client.plugins.microbot.util.Global.sleepUntil;

/**
 * Clicks the actual ground-item "Take" menu action, NOT the center of its
 * projected ground tile. A physical click can hit the floor or another
 * overlapping model; Microbot's native TileItem API builds the RuneLite
 * item-specific menu entry using the item ID, scene tile, world-view ID,
 * and the current ground action index.
 *
 * The caller must validate ownership, area, reachability, and inventory
 * changes. A true return means the action was dispatched, not looted.
 */
final class KSPGELooterTakeClick
{
    private static final int MENU_CLOSE_TIMEOUT_MS = 800;
    private static final int CAMERA_SETTLE_TIMEOUT_MS = 700;

    private KSPGELooterTakeClick() {}

    static boolean click(Rs2TileItemModel item)
    {
        if (item == null || item.isDespawned()
                || item.getLocalLocation() == null || !closeOpenMenu())
            return false;

        // A selected spell/item changes the RuneLite action to
        // WIDGET_TARGET_ON_GROUND_ITEM, which would NOT pick up the loot.
        if (Microbot.getClient().isWidgetSelected()) return false;

        // Most nearby GE loot is already in view. Only move the camera
        // when RuneLite's tile projection reports that this item is off
        // screen; never churn the camera on every repeated Take attempt.
        LocalPoint target = item.getLocalLocation();
        if (!Rs2Camera.isTileOnScreen(target))
        {
            Rs2Camera.turnTo(target);
            // Give the camera a brief chance to settle before issuing
            // Take. The menu-entry interaction can still target the item
            // when the tile remains outside the viewport (e.g. at range).
            sleepUntil(() -> item.isDespawned()
                    || Rs2Camera.isTileOnScreen(target), CAMERA_SETTLE_TIMEOUT_MS);
            if (item.isDespawned()) return false;
        }

        // Rs2TileItemModel.pickup() resolves the exact Take option rather
        // than relying on a canvas tile/model hitbox.
        return item.pickup();
    }

    private static boolean isMenuOpen()
    {
        return Microbot.getClientThread()
                .runOnClientThreadOptional(() -> Microbot.getClient().isMenuOpen())
                .orElse(false);
    }

    private static boolean closeOpenMenu()
    {
        if (!isMenuOpen()) return true;
        Rs2Keyboard.keyPress(KeyEvent.VK_ESCAPE);
        return sleepUntil(() -> !isMenuOpen(), MENU_CLOSE_TIMEOUT_MS);
    }
}
