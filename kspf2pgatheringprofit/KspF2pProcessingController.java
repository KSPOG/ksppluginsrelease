package net.runelite.client.plugins.microbot.kspf2pgatheringprofit;

import java.util.HashMap;
import java.util.Map;
import net.runelite.api.Skill;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.kspbank.KspVerifiedBank;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.api.tileobject.models.Rs2TileObjectModel;
import net.runelite.client.plugins.microbot.util.grandexchange.Rs2GrandExchange;
import net.runelite.client.plugins.microbot.util.grandexchange.models.WikiPrice;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;
import net.runelite.client.plugins.microbot.util.widget.Rs2Widget;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Minimal independent F2P processing executor. Works with owned bank stock
 * and verified positive price margins; never assumes the player has money or
 * buys materials, and never invokes an unrelated plugin's runtime.
 */
final class KspF2pProcessingController
{
    private static final Logger LOG = LoggerFactory.getLogger(KspF2pProcessingController.class);
    private static final WorldPoint F2P_FURNACE = new WorldPoint(3273, 3186, 0);
    private static final long ACTION_GAP_MS = 1_350L;
    private static final long NO_PROGRESS_MS = 12_000L;
    private static final long BANK_RETRY_MS = 8_000L;
    private final Map<Integer, Integer> priceCache = new HashMap<>();
    private long priceCacheAt, nextActionAt, lastProgressAt, lastPickAt;
    private long bankAttemptAt, nextBankDiagnosticAt;
    private int lastOutputCount, lastInputCount, failures;
    private volatile long lastProjectedGpHour;
    private volatile ProcessingProfitMethod method;
    private volatile String status = "Waiting for processing recipe";
    private volatile long grossOutputValue, inputCost;
    private volatile int made;

    void start()
    {
        method = null;
        priceCache.clear();
        priceCacheAt = nextActionAt = lastProgressAt = lastPickAt = 0L;
        bankAttemptAt = nextBankDiagnosticAt = 0L;
        failures = made = 0;
        lastProjectedGpHour = 0L;
        grossOutputValue = inputCost = 0L;
        status = "Waiting for processing recipe";
    }

    void reset()
    {
        method = null;
        status = "Stopped";
    }

    ProcessingProfitMethod method() { return method; }
    String status() { return status; }
    int itemsMade() { return made; }
    long grossOutputValue() { return grossOutputValue; }
    long realizedMargin() { return grossOutputValue - inputCost; }
    int estimatedGpHour() { return (int) lastProjectedGpHour; }

    /** Profit per hour AFTER GE sale tax and input prices, before travel. */
    int projectedProfitPerHour(ProcessingProfitMethod recipe)
    {
        if (recipe == null) return 0;
        long outputPrice = unitPrice(recipe.outputId);
        long ingredients = (long) recipe.firstAmount * unitPrice(recipe.firstId)
                + (long) recipe.secondAmount * unitPrice(recipe.secondId);
        if (outputPrice <= 0 || ingredients <= 0) return 0;
        // The F2P iron furnace success rate is 50% without a special effect.
        long netUnit = (recipe == ProcessingProfitMethod.IRON_BAR ? outputPrice / 2 : outputPrice)
                - ingredients - outputPrice / 50;
        long hourly = netUnit * recipe.unitsHour;
        return (int) Math.min(Integer.MAX_VALUE, Math.max(0, hourly));
    }

    private int unitPrice(int id)
    {
        if (id <= 0) return 0;
        long now = System.currentTimeMillis();
        if (priceCacheAt == 0L || now - priceCacheAt > 60_000L)
        {
            priceCache.clear();
            priceCacheAt = now;
        }
        Integer value = priceCache.get(id);
        if (value != null) return value;
        WikiPrice quote = Rs2GrandExchange.getRealTimePrices(id);
        int sell = quote == null ? 0 : Math.min(quote.buyPrice, quote.sellPrice);
        if (sell <= 0 && quote != null) sell = Math.max(quote.buyPrice, quote.sellPrice);
        priceCache.put(id, Math.max(0, sell));
        return Math.max(0, sell);
    }

    boolean hasStock(ProcessingProfitMethod recipe)
    {
        if (recipe == null) return false;
        return available(recipe.firstId) >= recipe.firstAmount
                && (recipe.secondId == 0 || available(recipe.secondId) >= recipe.secondAmount)
                && (recipe.toolId == 0 || available(recipe.toolId) > 0);
    }

    private int available(int itemId)
    {
        if (itemId <= 0) return Integer.MAX_VALUE;
        int inInventory = Rs2Inventory.itemQuantity(itemId);
        int inBank = 0;
        if (Rs2Bank.getBankLiveEpoch() > 0)
        {
            try
            {
                inBank = Rs2Bank.bankItems().stream()
                        .filter(item -> item.getId() == itemId)
                        .mapToInt(item -> item.getQuantity()).sum();
            }
            catch (RuntimeException ex)
            {
                LOG.debug("KSP processing bank snapshot unavailable for {}", itemId);
            }
        }
        return Math.max(0, inInventory) + Math.max(0, inBank);
    }

    ProcessingProfitMethod selectBest(KspF2pGatheringProfitConfig config, Skill filter)
    {
        ProcessingProfitMethod best = null;
        int bestScore = 0;
        for (ProcessingProfitMethod candidate : ProcessingProfitMethod.values())
        {
            if (filter != null && candidate.skill != filter) continue;
            if (config.processingTarget() != KspF2pGatheringProfitConfig.ProcessingTarget.AUTO
                    && !candidate.name().equals(config.processingTarget().name())) continue;
            if (Rs2Player.getRealSkillLevel(candidate.skill) < candidate.level) continue;
            if (!hasStock(candidate)) continue;
            int value = projectedProfitPerHour(candidate);
            if (value > bestScore)
            {
                best = candidate;
                bestScore = value;
            }
        }
        return best;
    }

    void choose(ProcessingProfitMethod next)
    {
        if (next == method) return;
        method = next;
        nextActionAt = lastProgressAt = bankAttemptAt = 0L;
        lastOutputCount = lastInputCount = 0;
        if (next == null)
        {
            status = "No profitable stocked processing recipe";
            lastProjectedGpHour = 0L;
            return;
        }
        lastProjectedGpHour = projectedProfitPerHour(next);
        status = "Selected " + next.outputName;
        LOG.info("KSP F2P processing selected | skill={} recipe={} marginGpHour={}",
                next.skill, next.name(), lastProjectedGpHour);
    }

    void tick(KspF2pGatheringProfitConfig config)
    {
        ProcessingProfitMethod recipe = method;
        if (recipe == null)
        {
            if (System.currentTimeMillis() - lastPickAt >= 15_000L)
            {
                lastPickAt = System.currentTimeMillis();
                Skill filter = skillForMode(config.skillMode());
                choose(selectBest(config, filter));
            }
            return;
        }

        long now = System.currentTimeMillis();
        int produced = Rs2Inventory.itemQuantity(recipe.outputId);
        int remaining = Rs2Inventory.itemQuantity(recipe.firstId);
        if (lastProgressAt > 0L && (produced > lastOutputCount || remaining < lastInputCount))
        {
            int gain = Math.max(0, produced - lastOutputCount);
            made += gain;
            grossOutputValue += gain * (long) unitPrice(recipe.outputId);
            inputCost += gain * ((long) recipe.firstAmount * unitPrice(recipe.firstId)
                    + (long) recipe.secondAmount * unitPrice(recipe.secondId));
            lastProgressAt = now;
            failures = 0;
        }
        lastOutputCount = produced;
        lastInputCount = remaining;

        if (now < nextActionAt) return;
        if (Rs2Player.isAnimating())
        {
            status = "Processing " + recipe.outputName;
            return;
        }

        // A bank trip ends each batch; prefer the selected recipe while stock
        // remains, and return to AUTO selection when its inputs are exhausted.
        if (remaining < recipe.firstAmount
                || recipe.secondId > 0 && Rs2Inventory.itemQuantity(recipe.secondId) < recipe.secondAmount)
        {
            // Bank travel and withdrawal are not processing stalls. Restart
            // the production watchdog only after the next actual click.
            lastProgressAt = 0L;
            failures = 0;
            if (!Rs2Bank.isOpen())
            {
                // A previous bank route can still be active after the
                // initiating call returns. Never override it with another
                // bank command or a destination walk every scheduler tick.
                status = "Opening bank for " + recipe.outputName;
                if (Rs2Player.isMoving() || Rs2Walker.getCurrentTarget() != null)
                {
                    if (now >= nextBankDiagnosticAt)
                    {
                        LOG.info("KSP F2P processing bank travel pending | recipe={} player={} walkerTarget={}",
                                recipe.name(), Rs2Player.getWorldLocation(), Rs2Walker.getCurrentTarget());
                        nextBankDiagnosticAt = now + 15_000L;
                    }
                    return;
                }
                if (bankAttemptAt > 0L && now - bankAttemptAt < BANK_RETRY_MS)
                    return;
                bankAttemptAt = now;
                LOG.info("KSP F2P processing opening bank | recipe={} firstInv={} secondInv={} outputInv={}",
                        recipe.name(), remaining,
                        recipe.secondId == 0 ? 0 : Rs2Inventory.itemQuantity(recipe.secondId), produced);
                KspVerifiedBank.walkToBankAndOpenBank();
                nextActionAt = System.currentTimeMillis() + ACTION_GAP_MS;
                return;
            }
            bankAttemptAt = 0L;

            if (produced > 0 || Rs2Inventory.emptySlotCount() < 7)
            {
                status = "Depositing finished outputs";
                Rs2Bank.depositAll();
                nextActionAt = now + ACTION_GAP_MS;
                return;
            }

            if (!hasStock(recipe))
            {
                status = "Out of inputs: " + recipe.outputName;
                choose(null);
                Rs2Bank.closeBank();
                nextActionAt = now + 15_000L;
                return;
            }
            if (recipe.toolId > 0 && !Rs2Inventory.hasItem(recipe.toolId))
            {
                status = "Withdrawing " + recipe.toolName;
                Rs2Bank.withdrawOne(recipe.toolId);
                nextActionAt = now + ACTION_GAP_MS;
                return;
            }
            // Do not fill the entire inventory with the first component of a
            // two-input recipe. Leave space for the matching second component.
            if (remaining < recipe.firstAmount)
            {
                int count = recipe.secondId == 0 ? 26 : 12;
                status = "Withdrawing input for " + recipe.outputName;
                Rs2Bank.withdrawX(recipe.firstId, count * recipe.firstAmount);
                nextActionAt = now + ACTION_GAP_MS;
                return;
            }
            if (recipe.secondId > 0
                    && Rs2Inventory.itemQuantity(recipe.secondId) < recipe.secondAmount)
            {
                status = "Withdrawing second input";
                Rs2Bank.withdrawX(recipe.secondId,
                        Math.min(27 - Rs2Inventory.count(), 12 * recipe.secondAmount));
                nextActionAt = now + ACTION_GAP_MS;
                return;
            }
            Rs2Bank.closeBank();
            nextActionAt = now + ACTION_GAP_MS;
            return;
        }

        if (Rs2Bank.isOpen())
        {
            status = "Batch inputs ready - closing bank";
            Rs2Bank.closeBank();
            nextActionAt = now + ACTION_GAP_MS;
            return;
        }
        bankAttemptAt = 0L;

        if (lastProgressAt > 0L && now - lastProgressAt > NO_PROGRESS_MS)
        {
            failures++;
            if (failures >= 3)
            {
                status = "Production stalled; manual review required";
                return;
            }
            lastProgressAt = now;
        }

        if (!recipe.furnace)
        {
            if (Rs2Widget.isProductionWidgetOpen())
            {
                status = "Selecting production quantity";
                Rs2Widget.enableQuantityOption("All");
                Rs2Widget.handleProcessingInterface(recipe.outputName);
                nextActionAt = now + ACTION_GAP_MS;
                return;
            }
            if (recipe.toolId > 0)
            {
                status = "Combining " + recipe.toolName + " and inputs";
                if (Rs2Inventory.get(recipe.firstId) == null) return;
                Rs2Inventory.combine(recipe.toolName,
                        Rs2Inventory.get(recipe.firstId).getName());
            }
            else
            {
                status = "Combining crafting inputs";
                if (Rs2Inventory.get(recipe.firstId) == null || Rs2Inventory.get(recipe.secondId) == null) return;
                Rs2Inventory.combine(Rs2Inventory.get(recipe.firstId).getName(),
                        Rs2Inventory.get(recipe.secondId).getName());
            }
        }
        else
        {
            WorldPoint current = Rs2Player.getWorldLocation();
            if (current == null) return;
            if (current.getPlane() != F2P_FURNACE.getPlane() || current.distanceTo2D(F2P_FURNACE) > 15)
            {
                status = "Walking to Al Kharid furnace";
                if (!Rs2Player.isMoving() && Rs2Walker.getCurrentTarget() == null)
                    Rs2Walker.walkTo(F2P_FURNACE, 4);
                return;
            }
            if (Rs2Widget.isSmithingWidgetOpen() || Rs2Widget.isProductionWidgetOpen())
            {
                status = "Smelting " + recipe.outputName;
                Rs2Widget.enableQuantityOption("All");
                if (!Rs2Widget.handleProcessingInterface(recipe.outputName))
                    Rs2Widget.clickWidget(recipe.outputName, true);
            }
            else
            {
                status = "Opening furnace";
                Rs2TileObjectModel furnace = Microbot.getRs2TileObjectCache().query()
                        .withName("Furnace")
                        .within(F2P_FURNACE, 8)
                        .nearestOnClientThread();
                if (furnace != null) furnace.click("Smelt");
                else status = "Waiting for reachable Al Kharid furnace";
            }
        }
        if (lastProgressAt == 0L) lastProgressAt = now;
        nextActionAt = now + ACTION_GAP_MS;
    }

    static Skill skillForMode(KspF2pGatheringProfitConfig.SkillMode mode)
    {
        switch (mode)
        {
            case COOKING: return Skill.COOKING;
            case CRAFTING: return Skill.CRAFTING;
            case SMITHING: return Skill.SMITHING;
            default: return null;
        }
    }
}
