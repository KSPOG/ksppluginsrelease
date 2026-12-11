package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import net.runelite.api.coords.WorldPoint;
import net.runelite.api.ObjectComposition;
import net.runelite.api.NPCComposition;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.api.tileobject.models.Rs2TileObjectModel;
import net.runelite.client.plugins.microbot.api.npc.models.Rs2NpcModel;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.bank.enums.BankLocation;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;
import net.runelite.client.plugins.microbot.util.camera.Rs2Camera;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Routes exclusively to accessible surface F2P banks. The generic nearest
 * bank heuristic can select members-only locations such as Cook's Guild.
 *
 * The destination is sticky throughout a banking attempt so an intermediate
 * player movement or an unrelated world-object scan cannot redirect it.
 */
final class KspF2pProfitBank
{
    private static final Logger LOG = LoggerFactory.getLogger(KspF2pProfitBank.class);
    private static final BankLocation[] F2P_BANKS = {
        BankLocation.VARROCK_WEST,
        BankLocation.VARROCK_EAST,
        BankLocation.GRAND_EXCHANGE,
        BankLocation.EDGEVILLE,
        BankLocation.FALADOR_EAST,
        BankLocation.FALADOR_WEST,
        BankLocation.DRAYNOR_VILLAGE,
        BankLocation.AL_KHARID,
        BankLocation.LUMBRIDGE_FRONT
    };
    private static final int BANK_APPROACH_DISTANCE = 7;
    private static final int BANK_ENTITY_RADIUS = 12;
    private static final int BANK_CLICK_RADIUS = 9;
    private static final long BANK_INTERACTION_ACK_MS = 5_000L;
    private static final long MISSING_TARGET_LOG_MS = 15_000L;

    private static BankLocation destination;
    private static long lastWalkRequestAt;
    private static long lastOpenAttemptAt;
    private static long lastMissingTargetLogAt;
    private static int lastClickedEntityId = -1;

    private KspF2pProfitBank() {}

    static synchronized void reset()
    {
        destination = null;
        lastWalkRequestAt = 0L;
        lastOpenAttemptAt = 0L;
        lastMissingTargetLogAt = 0L;
        lastClickedEntityId = -1;
    }

    static boolean open()
    {
        return open(null);
    }

    static synchronized boolean open(BankLocation preferred)
    {
        if (Rs2Bank.isOpen())
        {
            reset();
            return true;
        }

        WorldPoint player = Rs2Player.getWorldLocation();
        if (player == null) return false;

        // A previous banking request may have stopped without opening the
        // bank (e.g. AUTO switched to furnace production). Reevaluate the
        // destination if no bank route is in progress and the player is now
        // substantially closer to a DIFFERENT accessible F2P bank.
        BankLocation nearest = preferred == null ? chooseBank(player) : preferred;
        boolean activeRoute = Rs2Player.isMoving() || Rs2Walker.getCurrentTarget() != null;
        if (destination == null ||
                (!activeRoute && nearest != destination &&
                        (preferred != null || player.distanceTo2D(nearest.getWorldPoint()) + 15
                                < player.distanceTo2D(destination.getWorldPoint()))))
        {
            BankLocation old = destination;
            destination = nearest;
            lastWalkRequestAt = lastOpenAttemptAt = 0L;
            LOG.info("KSP F2P bank destination | old={} selected={} tile={} player={}",
                    old, destination, destination.getWorldPoint(), player);
        }

        WorldPoint target = destination.getWorldPoint();
        long now = System.currentTimeMillis();
        // A bank click is asynchronous. Give the bank widget sufficient
        // time to appear instead of sending duplicate clicks every tick.
        if (now - lastOpenAttemptAt < BANK_INTERACTION_ACK_MS) return false;

        // A bank *destination* does not constrain KspVerifiedBank.openBank():
        // that helper searches EVERY loaded booth, which led it to the
        // Cook's Guild booth at 3147,3449 even while standing at the GE.
        // Query both entity type AND coordinates before issuing any click.
        Rs2TileObjectModel booth = Microbot.getRs2TileObjectCache().query()
                .fromWorldView()
                .withName("Bank booth")
                .within(target, BANK_ENTITY_RADIUS)
                .within(BANK_CLICK_RADIUS)
                // World objects named "Bank booth" may be decorations or
                // inactive variants. Only an exposed Bank action is usable.
                .where(object -> hasBankAction(object) && object.isReachable()
                        && object.getLocalLocation() != null
                        && Rs2Camera.isTileOnScreen(object.getLocalLocation()))
                .nearestOnClientThread();

        if (booth != null)
        {
            if (Rs2Walker.getCurrentTarget() != null) Rs2Walker.setTarget(null);
            lastOpenAttemptAt = now;
            lastClickedEntityId = booth.getId();
            LOG.info("KSP F2P bank interaction | destination={} type=booth id={} tile={} player={}",
                    destination, booth.getId(), booth.getWorldLocation(), player);
            if (booth.click("Bank")) return confirmOpened();
            LOG.warn("KSP F2P bank booth interaction failed | id={} destination={} - trying banker",
                    booth.getId(), destination);
        }

        // Grand Exchange and other F2P banks expose Banker NPCs. Do not
        // ignore them merely because an unrelated booth exists in the scene.
        Rs2NpcModel banker = Microbot.getRs2NpcCache().query()
                .fromWorldView()
                .withName("Banker")
                .within(target, BANK_ENTITY_RADIUS)
                .within(BANK_CLICK_RADIUS)
                .where(npc -> hasBankAction(npc) && npc.isReachable()
                        && npc.getLocalLocation() != null
                        && Rs2Camera.isTileOnScreen(npc.getLocalLocation()))
                .nearestOnClientThread();
        if (banker != null)
        {
            if (Rs2Walker.getCurrentTarget() != null) Rs2Walker.setTarget(null);
            lastOpenAttemptAt = now;
            lastClickedEntityId = banker.getId();
            LOG.info("KSP F2P bank interaction | destination={} type=banker id={} tile={} player={}",
                    destination, banker.getId(), banker.getWorldLocation(), player);
            if (banker.click("Bank")) return confirmOpened();
            LOG.warn("KSP F2P banker interaction failed | id={} destination={}",
                    banker.getId(), destination);
        }

        if (player.getPlane() != target.getPlane()
                || player.distanceTo2D(target) > 1)
        {
            // A previously issued walk is still in flight; never overwrite it
            // with another nearest-bank result, especially Cook's Guild.
            if (!Rs2Player.isMoving()
                    && Rs2Walker.getCurrentTarget() == null
                    && System.currentTimeMillis() - lastWalkRequestAt >= 3_000L)
            {
                lastWalkRequestAt = System.currentTimeMillis();
                Rs2Walker.walkTo(target, 1);
            }
            return false;
        }


        if (Rs2Player.isMoving()) return false;
        // Never invoke a global booth scan or click a distant/members-only
        // target. The current trip remains pinned to the same F2P bank.
        if (now - lastMissingTargetLogAt >= MISSING_TARGET_LOG_MS)
        {
            lastMissingTargetLogAt = now;
            LOG.warn("KSP F2P bank no usable Bank action | destination={} target={} player={} booth={} banker={} lastClickedId={}",
                    destination, target, player,
                    booth == null ? "none" : booth.getWorldLocation(),
                    banker == null ? "none" : banker.getWorldLocation(), lastClickedEntityId);
        }
        return false;
    }

    private static boolean hasBankAction(Rs2TileObjectModel object)
    {
        if (object == null) return false;
        ObjectComposition composition = object.getObjectComposition();
        return composition != null && containsBankAction(composition.getActions());
    }

    private static boolean hasBankAction(Rs2NpcModel npc)
    {
        if (npc == null) return false;
        NPCComposition definition = Microbot.getClient().getNpcDefinition(npc.getId());
        return definition != null && containsBankAction(definition.getActions());
    }

    private static boolean containsBankAction(String[] actions)
    {
        if (actions == null) return false;
        for (String action : actions)
            if (action != null && "Bank".equalsIgnoreCase(action.trim()))
                return true;
        return false;
    }

    private static boolean confirmOpened()
    {
        if (!Rs2Bank.isOpen()) return false;
        reset();
        return true;
    }

    private static BankLocation chooseBank(WorldPoint player)
    {
        BankLocation closest = F2P_BANKS[0];
        int distance = Integer.MAX_VALUE;
        for (BankLocation bank : F2P_BANKS)
        {
            WorldPoint point = bank.getWorldPoint();
            int candidate = player.distanceTo2D(point);
            if (candidate < distance)
            {
                distance = candidate;
                closest = bank;
            }
        }
        return closest;
    }
}
