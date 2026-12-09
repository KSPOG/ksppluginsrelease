package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.kspbank.KspVerifiedBank;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.bank.enums.BankLocation;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;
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

    private static BankLocation destination;
    private static long lastWalkRequestAt;
    private static long lastOpenAttemptAt;

    private KspF2pProfitBank() {}

    static synchronized void reset()
    {
        destination = null;
        lastWalkRequestAt = 0L;
        lastOpenAttemptAt = 0L;
    }

    static synchronized boolean open()
    {
        if (Rs2Bank.isOpen())
        {
            reset();
            return true;
        }

        WorldPoint player = Rs2Player.getWorldLocation();
        if (player == null) return false;

        if (destination == null)
        {
            destination = chooseBank(player);
            LOG.info("KSP F2P bank destination | selected={} location={} player={}",
                    destination, destination.getWorldPoint(), player);
        }

        WorldPoint target = destination.getWorldPoint();
        if (player.getPlane() != target.getPlane()
                || player.distanceTo2D(target) > BANK_APPROACH_DISTANCE)
        {
            // A previously issued walk is still in flight; never overwrite it
            // with another nearest-bank result, especially Cook's Guild.
            if (!Rs2Player.isMoving()
                    && Rs2Walker.getCurrentTarget() == null
                    && System.currentTimeMillis() - lastWalkRequestAt >= 3_000L)
            {
                lastWalkRequestAt = System.currentTimeMillis();
                Rs2Walker.walkTo(target, 3);
            }
            return false;
        }

        if (Rs2Player.isMoving()) return false;
        long now = System.currentTimeMillis();
        if (now - lastOpenAttemptAt < 2_500L) return false;
        lastOpenAttemptAt = now;

        // Only interact after reaching the selected ordinary bank. At this
        // distance, nearby bank booths/bankers belong to that bank.
        boolean opened = KspVerifiedBank.openBank();
        if (opened || Rs2Bank.isOpen())
        {
            reset();
            return true;
        }
        LOG.debug("KSP F2P bank open pending | bank={} player={}", destination, player);
        return false;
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
