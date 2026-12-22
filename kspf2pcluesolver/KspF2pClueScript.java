package net.runelite.client.plugins.microbot.kspf2pcluesolver;

import net.runelite.client.plugins.microbot.kspsupport.KspGePrices;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import net.runelite.api.GrandExchangeOffer;
import net.runelite.api.GrandExchangeOfferState;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetInfo;
import net.runelite.client.plugins.cluescrolls.clues.emote.Emote;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.Script;
import net.runelite.client.plugins.microbot.globval.enums.InterfaceTab;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.dialogues.Rs2Dialogue;
import net.runelite.client.plugins.microbot.util.equipment.Rs2Equipment;
import net.runelite.client.plugins.microbot.util.grandexchange.GrandExchangeAction;
import net.runelite.client.plugins.microbot.util.grandexchange.GrandExchangeRequest;
import net.runelite.client.plugins.microbot.util.grandexchange.GrandExchangeSlots;
import net.runelite.client.plugins.microbot.util.grandexchange.Rs2GrandExchange;
import net.runelite.client.plugins.microbot.util.grandexchange.models.WikiPrice;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.npc.Rs2Npc;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.tabs.Rs2Tab;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;
import net.runelite.client.plugins.microbot.util.widget.Rs2Widget;

/**
 * Experimental beginner clue solver. All game interactions occur on a single
 * scheduled script thread; event callbacks only cache observations.
 * No automatic breaks or world hopping.
 */
public final class KspF2pClueScript extends Script
{
    private static final Logger log = LoggerFactory.getLogger(KspF2pClueScript.class);
    private static final int CLUE_ID = ItemID.TRAIL_CLUE_BEGINNER;
    private static final int COINS = ItemID.COINS;
    private static final long ACTION_GAP = 1_000L;
    private static final long READ_GAP = 4_000L;
    private static final long CLUE_BANK_REFRESH_MS = 45_000L;
    private static final long BANK_RETRY_MS = 4_000L;
    private static final long RELDO_INTERACT_COOLDOWN_MS = 8_000L;
    private static final long DIAGNOSTIC_INTERVAL_MS = 30_000L;
    private static final WorldPoint GE = new WorldPoint(3164, 3487, 0);

    private volatile String status = "Idle";
    private volatile String clueName = "None";
    private volatile String neededItem = "-";
    private volatile BeginnerClueCatalog.Step step;
    private volatile long startedAt, completed, committedGp;
    private volatile boolean running;
    private volatile int pendingMapGroup = -1;
    private volatile boolean deviceFeedback, deviceShaking, progressMessage;
    private volatile BeginnerClueCatalog.Step pendingCharlieStep;
    private volatile boolean clueWidgetPending;
    private long nextClueBankCheckAt, nextClueWithdrawAt, nextDiagnosticAt, nextReldoActionAt;
    private long nextRequiredItemActionAt;
    private int clueWithdrawAttempts, neededItemAttempts, reldoAttempts;
    // Shared conversation state for ALL NPC/clue dialogue, not Reldo only.
    private int conversationAttempts;
    private long nextConversationAt, nextNpcTalkAt;
    private String lastConversationFrame = "";
    private String conversationNpc = "";
    private int npcTalkAttempts;
    private boolean hadClueInInventory, verifyStepAfterAction, coinsWithdrawnForStep;
    private String lastNeededAttemptItem = "";
    private String previousStatus = "";

    private final Set<String> bankChecked = new HashSet<>();
    private KspF2pClueConfig config;
    private String lastStepKey;
    private long nextActionAt, nextReadAt, nextBankAt, offerPlacedAt;
    private int activePurchaseId = -1;
    private int hotColdAreaIndex, hotColdTileIndex;
    private long lastHotColdDigAt;
    private long deviceRequestedAt;
    private int deviceAttempts;
    private boolean waitingForDevice;
    private int lastCasketCount;

    public boolean run(KspF2pClueConfig config)
    {
        this.config = config;
        status = "Waiting for beginner clue";
        startedAt = System.currentTimeMillis();
        completed = 0;
        committedGp = 0;
        nextActionAt = nextReadAt = nextBankAt = 0;
        nextClueBankCheckAt = nextClueWithdrawAt = nextDiagnosticAt = nextReldoActionAt = 0;
        nextRequiredItemActionAt = 0;
        clueWithdrawAttempts = neededItemAttempts = reldoAttempts = 0;
        conversationAttempts = npcTalkAttempts = 0;
        nextConversationAt = nextNpcTalkAt = 0L;
        lastConversationFrame = conversationNpc = "";
        hadClueInInventory = verifyStepAfterAction = clueWidgetPending = coinsWithdrawnForStep = false;
        previousStatus = "";
        lastNeededAttemptItem = "";
        pendingCharlieStep = null;
        step = null;
        lastStepKey = null;
        bankChecked.clear();
        activePurchaseId = -1;
        hotColdAreaIndex = hotColdTileIndex = 0;
        lastHotColdDigAt = 0L;
        deviceRequestedAt = 0;
        deviceAttempts = 0;
        deviceFeedback = waitingForDevice = deviceShaking = false;
        progressMessage = false;
        running = true;
        log.info("[KSP Clue] Starting v{} | bankClueCheck=true, checkNeededItems=true, debug={}, autoBuy={}, maxUnit={}, maxSpend={}",
            KspF2pCluePlugin.VERSION, config.debugLogging(), config.autoBuy(), config.maxUnitPrice(), config.maxSessionSpend());
        mainScheduledFuture = scheduledExecutorService.scheduleWithFixedDelay(() ->
        {
            if (!running || !Microbot.isLoggedIn()) return;
            try
            {
                if (super.run())
                {
                    tick();
                    logStatusIfChanged();
                }
            }
            catch (Exception error)
            {
                status = "Error - see client log";
                log.error("[KSP Clue] Action failed | step={} status={}", lastStepKey, status, error);
                delay(2_000);
            }
        }, 0, 600, TimeUnit.MILLISECONDS);
        return true;
    }

    /** Called from RuneLite's event thread: do not interact with the game here. */
    public void onWidgetLoaded(int group)
    {
        if (BeginnerClueCatalog.fromMap(group) != null) pendingMapGroup = group;
        if (group == InterfaceID.TRAIL_CLUETEXT) clueWidgetPending = true;
    }

    public void onChatMessage(String message)
    {
        if (message == null) return;
        String normalized = strip(message).toLowerCase(Locale.ROOT);
        boolean shaking = normalized.contains("visibly shaking") || normalized.contains("shakes violently");
        if ((normalized.contains("the device") || normalized.contains("strange device"))
                && (normalized.contains("cold") || normalized.contains("warm")
                     || normalized.contains("hot") || normalized.contains("shaking") || shaking))
        {
            deviceFeedback = true;
            deviceShaking = shaking;
        }
        if (isClueProgressMessage(normalized)) progressMessage = true;
        // Charlie's assignment is often delivered through dialogue; listen
        // for chat mirrors as a backup to the live dialogue reader below.
        BeginnerClueCatalog.Step clue = BeginnerClueCatalog.fromText(normalized);
        if (clue != null && clue.kind == BeginnerClueCatalog.Kind.CHARLIE)
            pendingCharlieStep = clue;
    }

    private void tick()
    {
        long now = System.currentTimeMillis();
        if (config.debugLogging() && now >= nextDiagnosticAt)
        {
            nextDiagnosticAt = now + DIAGNOSTIC_INTERVAL_MS;
            log.info("[KSP Clue] Heartbeat | status={} step={} clueInv={} boxInv={} deviceInv={} bankOpen={} geOpen={} dialogue={} position={} bankNextIn={}ms",
                status, lastStepKey, Rs2Inventory.hasItem(CLUE_ID),
                Rs2Inventory.hasItem("Scroll box (beginner)"),
                Rs2Inventory.hasItem("Strange device"), Rs2Bank.isOpen(), Rs2GrandExchange.isOpen(),
                Rs2Dialogue.isInDialogue(), Rs2Player.getWorldLocation(),
                Math.max(0L, nextClueBankCheckAt - now));
        }
        if (now < nextActionAt) return;

        if ((progressMessage || verifyStepAfterAction) && handleClueRewardDialogue()) return;

        int caskets = Rs2Inventory.itemQuantity("Reward casket (beginner)");
        if (caskets > lastCasketCount) completed += caskets - lastCasketCount;
        lastCasketCount = caskets;

        boolean clueAdvanced = progressMessage;
        if (clueAdvanced)
        {
            progressMessage = false;
            step = null;
            lastStepKey = null;
            bankChecked.clear();
            pendingMapGroup = -1;
            clueWidgetPending = false;
            nextReadAt = 0;
            verifyStepAfterAction = false;
            nextClueBankCheckAt = 0;
            log.info("[KSP Clue] Clue progress detected; reopening scroll");
        }

        if (!Rs2Inventory.hasItem(CLUE_ID))
        {
            handleMissingClue(now);
            return;
        }

        if (!hadClueInInventory)
        {
            hadClueInInventory = true;
            clueWithdrawAttempts = 0;
            nextClueWithdrawAt = 0;
            log.info("[KSP Clue] Beginner clue detected in inventory");
        }

        if (activePurchaseId > 0)
        {
            handlePendingPurchase();
            return;
        }

        if (pendingCharlieStep != null)
        {
            BeginnerClueCatalog.Step candidate = pendingCharlieStep;
            pendingCharlieStep = null;
            acceptStep(candidate);
        }

        if (pendingMapGroup != -1)
        {
            int group = pendingMapGroup;
            pendingMapGroup = -1;
            acceptStep(BeginnerClueCatalog.fromMap(group));
        }

        // Only read an unknown clue or verify a completed interaction.
        // Never interrupt Reldo dialogue or hot/cold device processing.
        if (!clueAdvanced && (clueWidgetPending || step == null || verifyStepAfterAction))
        {
            clueWidgetPending = false;
            readClueTextIfOpen();
        }
        readCharlieAssignment();

        if (step == null)
        {
            if (now >= nextReadAt)
            {
                if (Rs2Bank.isOpen()) { status = "Closing bank before reading clue"; Rs2Bank.closeBank(); }
                else if (Rs2GrandExchange.isOpen()) { status = "Closing GE before reading clue"; Rs2GrandExchange.closeExchange(); }
                else if (!Rs2Dialogue.isInDialogue())
                {
                    status = "Reading unknown beginner clue";
                    boolean clicked = Rs2Inventory.interact(CLUE_ID, "Read");
                    diagnostic("Clue read clicked=" + clicked);
                }
                nextReadAt = now + READ_GAP;
                delay(ACTION_GAP);
            }
            return;
        }

        boolean digStep = step.kind == BeginnerClueCatalog.Kind.DIG || step.kind == BeginnerClueCatalog.Kind.HOT_COLD;
        if (verifyStepAfterAction && now >= nextReadAt && !Rs2Dialogue.isInDialogue()
                && !Rs2Bank.isOpen() && !Rs2GrandExchange.isOpen())
        {
            status = "Verifying clue after step interaction";
            boolean clicked = Rs2Inventory.interact(CLUE_ID, "Read");
            verifyStepAfterAction = digStep && !clicked;
            diagnostic("Clue progress verification clicked=" + clicked);
            nextReadAt = now + READ_GAP;
            delay(ACTION_GAP);
            return;
        }

        // Resolve NPC dialogue before banking, buying, movement or emotes.
        // This avoids abandoning Charlie's request or Reldo's confirmation.
        if (handleClueConversation(now)) return;
        if (digStep && verifyStepAfterAction)
        {
            status = "Waiting to reread clue after digging";
            return;
        }

        for (String name : step.requiredItems)
        {
            if (!hasNeededItem(name, step.kind == BeginnerClueCatalog.Kind.EMOTE))
            {
                neededItem = name;
                acquireItem(name);
                return;
            }
        }
        neededItem = "Ready";

        if (Rs2Bank.isOpen()) { Rs2Bank.closeBank(); delay(ACTION_GAP); return; }
        if (Rs2GrandExchange.isOpen())
        {
            status = "Closing Grand Exchange";
            Rs2GrandExchange.closeExchange();
            delay(ACTION_GAP);
            return;
        }
        switch (step.kind)
        {
            case NPC:
            case CHARLIE: handleNpc(); break;
            case EMOTE: handleEmote(); break;
            case DIG: handleDig(step.destination); break;
            case HOT_COLD: handleHotCold(); break;
            default: status = "Unsupported clue"; break;
        }
    }

    /** Checks the actual bank if the inventory has no beginner clue. */
    private void handleMissingClue(long now)
    {
        if (hadClueInInventory)
        {
            log.info("[KSP Clue] Clue left inventory; resetting step and rescanning bank");
            hadClueInInventory = false;
            nextClueBankCheckAt = 0;
            clueWithdrawAttempts = 0;
        }
        if (step != null)
        {
            step = null;
            lastStepKey = null;
            clueName = "None";
            neededItem = "-";
            activePurchaseId = -1;
            pendingMapGroup = -1;
            verifyStepAfterAction = false;
            bankChecked.clear();
        }

        if (Rs2Inventory.hasItem("Scroll box (beginner)"))
        {
            if (Rs2Bank.isOpen()) Rs2Bank.closeBank();
            else if (Rs2GrandExchange.isOpen()) Rs2GrandExchange.closeExchange();
            else
            {
                status = "Opening beginner scroll box from inventory";
                boolean clicked = Rs2Inventory.interact("Scroll box (beginner)", "Open");
                diagnostic("Scroll box clicked=" + clicked);
            }
            delay(ACTION_GAP);
            return;
        }

        if (Rs2Bank.isOpen())
        {
            boolean hasClue = Rs2Bank.hasItem(CLUE_ID);
            boolean hasBox = Rs2Bank.hasItem("Scroll box (beginner)", true);
            if (hasClue || hasBox)
            {
                if (now < nextClueWithdrawAt) return;
                String desired = hasClue ? "Clue scroll (beginner)" : "Scroll box (beginner)";
                if (clueWithdrawAttempts >= 3)
                {
                    status = "Clue bank withdrawal failed 3 times - check inventory space";
                    diagnostic("Bank retry limit for " + desired);
                    return;
                }
                status = "Withdrawing " + desired + " from bank";
                boolean clicked = hasClue ? Rs2Bank.withdrawOne(CLUE_ID) :
                                  Rs2Bank.withdrawOne("Scroll box (beginner)", true);
                clueWithdrawAttempts++;
                nextClueWithdrawAt = now + BANK_RETRY_MS;
                log.info("[KSP Clue] Withdrawing from bank | item={} success={} attempt={}/3",
                    desired, clicked, clueWithdrawAttempts);
                delay(ACTION_GAP);
                return;
            }
            clueWithdrawAttempts = 0;
            nextClueBankCheckAt = now + CLUE_BANK_REFRESH_MS;
            log.info("[KSP Clue] Bank scan complete: no beginner clue or scroll box | next={}s",
                CLUE_BANK_REFRESH_MS / 1000);
            Rs2Bank.closeBank();
            delay(ACTION_GAP);
            return;
        }

        if (now >= nextClueBankCheckAt && now >= nextBankAt)
        {
            if (Rs2GrandExchange.isOpen())
            {
                Rs2GrandExchange.closeExchange();
                delay(ACTION_GAP);
                return;
            }
            status = "Searching bank for beginner clue";
            boolean opened = Rs2Bank.walkToBankAndUseBank();
            diagnostic("Bank open requested, result=" + opened);
            nextBankAt = now + BANK_RETRY_MS;
            delay(ACTION_GAP);
            return;
        }

        if (config.openCaskets() && Rs2Inventory.hasItem("Reward casket (beginner)"))
        {
            status = "Opening beginner reward";
            boolean clicked = Rs2Inventory.interact("Reward casket (beginner)", "Open");
            diagnostic("Reward casket clicked=" + clicked);
            delay(ACTION_GAP);
            return;
        }
        status = "Waiting for beginner clue (inventory and bank checked)";
    }

    private void logStatusIfChanged()
    {
        if (!status.equals(previousStatus))
        {
            previousStatus = status;
            log.info("[KSP Clue] State | {} | step={} needed={}", status, lastStepKey, neededItem);
        }
    }

    private void diagnostic(String text)
    {
        if (config != null && config.debugLogging())
            log.info("[KSP Clue] Debug | {} | step={} status={}", text, lastStepKey, status);
    }

    private void requestClueVerification()
    {
        if (step != null)
        {
            verifyStepAfterAction = true;
            nextReadAt = System.currentTimeMillis() + 3_000L;
        }
    }

    private static boolean isClueProgressMessage(String normalized)
    {
        return normalized.contains("you have found another clue") || normalized.contains("you've found another clue")
            || normalized.contains("you’ve found another clue") || normalized.contains("you found another clue")
            || normalized.contains("you find another clue") || normalized.contains("you have completed a clue");
    }

    private boolean handleClueRewardDialogue()
    {
        if (!Rs2Dialogue.hasContinue()) return false;
        boolean clueReward = Microbot.getClientThread().runOnClientThreadOptional(() ->
        {
            Widget text = Microbot.getClient().getWidget(InterfaceID.Objectbox.TEXT);
            return text != null && !text.isHidden()
                && isClueProgressMessage(strip(text.getText()).toLowerCase(Locale.ROOT));
        }).orElse(false);
        if (!clueReward) return false;

        progressMessage = true;
        status = "Continuing to the next clue";
        Rs2Dialogue.clickContinue();
        delay(ACTION_GAP);
        return true;
    }

    private void readClueTextIfOpen()
    {
        String text = Microbot.getClientThread().runOnClientThreadOptional(() ->
        {
            Widget w = Microbot.getClient().getWidget(InterfaceID.TrailCluetext.TEXT);
            return w == null || w.isHidden() ? "" : w.getText();
        }).orElse("");
        BeginnerClueCatalog.Step found = BeginnerClueCatalog.fromText(text);
        if (found != null) acceptStep(found);
    }

    private void readCharlieAssignment()
    {
        if (!Rs2Dialogue.isInDialogue()) return;
        String text = Rs2Dialogue.getDialogueText();
        BeginnerClueCatalog.Step found = BeginnerClueCatalog.fromText(text);
        if (found != null && found.kind == BeginnerClueCatalog.Kind.CHARLIE)
            acceptStep(found);
    }

    private void acceptStep(BeginnerClueCatalog.Step candidate)
    {
        if (candidate == null || candidate.key.equals(lastStepKey)) return;
        step = candidate;
        lastStepKey = candidate.key;
        clueName = candidate.label;
        bankChecked.clear();
        hotColdAreaIndex = hotColdTileIndex = 0;
        lastHotColdDigAt = 0L;
        deviceRequestedAt = 0;
        deviceAttempts = 0;
        deviceFeedback = deviceShaking = waitingForDevice = false;
        verifyStepAfterAction = false;
        coinsWithdrawnForStep = false;
        neededItemAttempts = 0;
        lastNeededAttemptItem = "";
        nextRequiredItemActionAt = 0;
        reldoAttempts = 0;
        conversationAttempts = npcTalkAttempts = 0;
        lastConversationFrame = conversationNpc = "";
        nextConversationAt = nextNpcTalkAt = 0L;
        nextReldoActionAt = 0;
        nextReadAt = System.currentTimeMillis() + READ_GAP;
        log.info("[KSP Clue] New step | kind={} key={} label={} target={} requirements={}",
            candidate.kind, candidate.key, candidate.label, candidate.destination,
            java.util.Arrays.toString(candidate.requiredItems));
        status = "Identified: " + candidate.label;
    }

    private boolean hasNeededItem(String name, boolean equip)
    {
        if (equip) return Rs2Equipment.isWearing(name);
        return Rs2Inventory.hasItem(name) || Rs2Equipment.isWearing(name);
    }

    private void acquireItem(String name)
    {
        long now = System.currentTimeMillis();

        // Recheck inventory/equipment before every purchase decision.
        if (hasNeededItem(name, step.kind == BeginnerClueCatalog.Kind.EMOTE))
        {
            diagnostic("Item already available: " + name);
            return;
        }
        if (!name.equals(lastNeededAttemptItem))
        {
            lastNeededAttemptItem = name;
            neededItemAttempts = 0;
            nextRequiredItemActionAt = 0;
        }

        if (Rs2Inventory.hasItem(name) && step.kind == BeginnerClueCatalog.Kind.EMOTE)
        {
            if (Rs2Bank.isOpen())
            {
                status = "Closing bank before equipping " + name;
                Rs2Bank.closeBank();
                delay(ACTION_GAP);
                return;
            }
            if (Rs2GrandExchange.isOpen())
            {
                status = "Closing GE before equipping " + name;
                Rs2GrandExchange.closeExchange();
                delay(ACTION_GAP);
                return;
            }
            if (now < nextRequiredItemActionAt) return;
            if (neededItemAttempts >= 3)
            {
                status = "Cannot equip " + name + " after 3 attempts - check equipment";
                return;
            }
            status = "Equipping " + name + " from inventory";
            boolean clicked = Rs2Inventory.interact(name, "Wear");
            if (!clicked) clicked = Rs2Inventory.interact(name, "Wield");
            neededItemAttempts++;
            nextRequiredItemActionAt = now + BANK_RETRY_MS;
            log.info("[KSP Clue] Equip | item={} success={} attempt={}/3",
                name, clicked, neededItemAttempts);
            delay(ACTION_GAP);
            return;
        }

        if (!bankChecked.contains(name))
        {
            if (!Rs2Bank.isOpen())
            {
                if (now < nextBankAt) return;
                status = "Checking bank for required item: " + name;
                boolean opened = Rs2Bank.walkToBankAndUseBank();
                diagnostic("Required item bank open " + name + " success=" + opened);
                nextBankAt = now + BANK_RETRY_MS;
                delay(ACTION_GAP);
                return;
            }

            Rs2Bank.setWithdrawAsItem();
            if (Rs2Bank.hasItem(name, true))
            {
                if (now < nextRequiredItemActionAt) return;
                if (neededItemAttempts >= 3)
                {
                    status = "Could not withdraw " + name + " after 3 attempts - check inventory space";
                    return; // Item exists in bank: never buy a duplicate.
                }
                status = "Withdrawing required item: " + name;
                boolean clicked = Rs2Bank.withdrawOne(name, true);
                neededItemAttempts++;
                nextRequiredItemActionAt = now + BANK_RETRY_MS;
                log.info("[KSP Clue] Required item bank withdrawal | item={} success={} attempt={}/3",
                    name, clicked, neededItemAttempts);
                delay(ACTION_GAP);
                return;
            }
            bankChecked.add(name);
            neededItemAttempts = 0;
            nextRequiredItemActionAt = 0;
            log.info("[KSP Clue] Required item absent from inventory/equipment/bank: {} | autoBuy={}",
                name, config.autoBuy());
            // Only withdraw coins once per clue step, preventing bank loops.
            if (config.autoBuy() && !coinsWithdrawnForStep && Rs2Bank.hasItem(COINS)
                    && Rs2Inventory.itemQuantity(COINS) < config.maxSessionSpend())
            {
                coinsWithdrawnForStep = true;
                status = "Withdrawing coins for required item purchase";
                boolean clicked = Rs2Bank.withdrawAll(COINS);
                log.info("[KSP Clue] Coin withdrawal for GE | success={} availableInvBefore={}",
                    clicked, Rs2Inventory.itemQuantity(COINS));
                delay(ACTION_GAP);
                return;
            }
        }

        if (!config.autoBuy())
        {
            status = "Required item missing (GE disabled): " + name;
            return;
        }
        if (Rs2Bank.isOpen())
        {
            status = "Bank checked; closing to buy " + name;
            Rs2Bank.closeBank();
            delay(ACTION_GAP);
            return;
        }
        // No GE offer before proving the item is absent everywhere.
        placeOrCollectBuy(name);
    }

    private void placeOrCollectBuy(String name)
    {
        int id = itemId(name);
        if (id <= 0) { status = "No approved item ID for " + name; return; }

        if (!Rs2GrandExchange.isOpen())
        {
            status = "Walking to Grand Exchange";
            WorldPoint here = Rs2Player.getWorldLocation();
            if (here == null || here.distanceTo2D(GE) > 12)
            {
                Rs2GrandExchange.walkToGrandExchange();
                delay(1_500);
                return;
            }
            Rs2GrandExchange.openExchange();
            delay(ACTION_GAP);
            return;
        }
        if (Rs2GrandExchange.isOfferScreenOpen())
        {
            Rs2GrandExchange.backToOverview();
            delay(ACTION_GAP);
            return;
        }
        GrandExchangeSlots existing = Rs2GrandExchange.findSlotForItem(id, false);
        if (existing != null)
        {
            activePurchaseId = id;
            offerPlacedAt = System.currentTimeMillis();
            handlePendingPurchase();
            return;
        }

        int remaining = config.maxSessionSpend() - (int) Math.min(Integer.MAX_VALUE, committedGp);
        WikiPrice wiki = KspGePrices.realTimePrices(id, config.priceSource());
        if (wiki == null || wiki.buyPrice <= 0)
        {
            status = "No verified market quote: " + name;
            return;
        }
        long estimate = KspGePrices.passiveBuy(wiki.sellPrice,wiki.buyPrice,config.pricePremium(),0);
        if (estimate <= 0 || estimate > config.maxUnitPrice() || estimate > remaining)
        {
            status = "GE purchase exceeds spending cap: " + name;
            return;
        }
        int offerPrice = (int) estimate;
        if (Rs2Inventory.itemQuantity(COINS) < offerPrice)
        {
            status = "Insufficient coins for " + name;
            return;
        }
        GrandExchangeSlots slot = findFreeF2pSlot();
        if (slot == null) { status = "All 3 F2P GE slots occupied"; return; }

        status = "Buying " + name + " for " + offerPrice + " GP";
        GrandExchangeRequest request = GrandExchangeRequest.builder()
            .slot(slot).action(GrandExchangeAction.BUY).itemName(name).exact(true)
            .quantity(1).price(offerPrice).closeAfterCompletion(false).build();
        if (Rs2GrandExchange.processOffer(request))
        {
            // Conservative cap: committed offers are treated as spent even
            // if a partial fill later returns coins.
            committedGp += offerPrice;
            log.info("[KSP Clue] GE buy order submitted | item={} id={} unitPrice={} spentCommitted={}",
                name, id, offerPrice, committedGp);
            activePurchaseId = id;
            offerPlacedAt = System.currentTimeMillis();
            delay(2_000);
        }
        else
        {
            status = "GE offer placement failed: " + name;
            delay(2_000);
        }
    }

    private GrandExchangeSlots findFreeF2pSlot()
    {
        return Microbot.getClientThread().runOnClientThreadOptional(() ->
        {
            GrandExchangeOffer[] offers = Microbot.getClient().getGrandExchangeOffers();
            for (int i = 0; i < 3 && i < GrandExchangeSlots.values().length; i++)
            {
                GrandExchangeOffer offer = offers != null && i < offers.length ? offers[i] : null;
                if (offer == null || offer.getState() == GrandExchangeOfferState.EMPTY)
                    return GrandExchangeSlots.values()[i];
            }
            return (GrandExchangeSlots) null;
        }).orElse(null);
    }

    private void handlePendingPurchase()
    {
        if (activePurchaseId <= 0) return;
        if (Rs2Inventory.hasItem(activePurchaseId))
        {
            status = "GE item received";
            activePurchaseId = -1;
            delay(ACTION_GAP);
            return;
        }
        if (!Rs2GrandExchange.isOpen())
        {
            status = "Reopening GE for collection";
            Rs2GrandExchange.openExchange();
            delay(1_500);
            return;
        }
        if (Rs2GrandExchange.isOfferScreenOpen())
        {
            Rs2GrandExchange.backToOverview();
            delay(ACTION_GAP);
            return;
        }
        GrandExchangeSlots slot = Rs2GrandExchange.findSlotForItem(activePurchaseId, false);
        if (slot == null)
        {
            status = "GE slot missing: inspect offers manually";
            return; // Never place a duplicate automatically.
        }
        Boolean bought = Microbot.getClientThread().runOnClientThreadOptional(() ->
        {
            GrandExchangeOffer[] all = Microbot.getClient().getGrandExchangeOffers();
            int index = slot.ordinal();
            return all != null && index < all.length && all[index] != null
                && all[index].getState() == GrandExchangeOfferState.BOUGHT;
        }).orElse(false);
        if (Boolean.TRUE.equals(bought))
        {
            status = "Collecting GE purchase";
            Rs2GrandExchange.collectAllToInventory();
            delay(1_500);
        }
        else if (System.currentTimeMillis() - offerPlacedAt > TimeUnit.MINUTES.toMillis(3))
            status = "GE offer pending: not cancelling automatically";
        else
            status = "Waiting for GE buy";
    }

    private void handleNpc()
    {
        WorldPoint player = Rs2Player.getWorldLocation();
        if (player == null) return;
        if (player.getPlane() != step.destination.getPlane()
                || player.distanceTo2D(step.destination) > step.radius)
        {
            status = "Walking: " + step.label;
            if (!Rs2Player.isMoving()) Rs2Walker.walkTo(step.destination, step.radius);
            delay(1_500);
            return;
        }
        if (Rs2Dialogue.hasSelectAnOption() || Rs2Dialogue.hasContinue()
            || Rs2Dialogue.isInDialogue())
        {
            handleClueConversation(System.currentTimeMillis());
            return;
        }
        long now = System.currentTimeMillis();
        if (now < nextNpcTalkAt) return;
        if (npcTalkAttempts >= 5)
        {
            status = "NPC clue interaction stalled after 5 attempts; manual review";
            return;
        }
        if (Rs2Npc.getNpc(step.npc, true) == null)
        {
            status = "Waiting for clue NPC: " + step.npc;
            return;
        }
        conversationNpc = step.npc;
        status = step.label;
        boolean interacted = Rs2Npc.interact(step.npc, "Talk-to");
        npcTalkAttempts++;
        nextNpcTalkAt = now + 5_000L;
        log.info("[KSP Clue] NPC clue talk | npc={} clicked={} attempt={}/5 step={}",
            step.npc, interacted, npcTalkAttempts, lastStepKey);
        delay(1_600L);
        if (interacted) requestClueVerification();
    }

    private void handleDig(WorldPoint spot)
    {
        WorldPoint player = Rs2Player.getWorldLocation();
        if (player == null) return;
        if (!spot.equals(player))
        {
            status = "Walking to dig tile";
            if (!Rs2Player.isMoving()) Rs2Walker.walkTo(spot, 0);
            delay(1_500);
            return;
        }
        status = "Digging: " + clueName;
        boolean clicked = Rs2Inventory.interact("Spade", "Dig");
        diagnostic("Dig clicked=" + clicked + " tile=" + spot);
        delay(2_000);
        if (clicked) requestClueVerification();
    }

    private void handleEmote()
    {
        WorldPoint player = Rs2Player.getWorldLocation();
        if (player == null) return;
        if (player.getPlane() != step.destination.getPlane()
                || player.distanceTo2D(step.destination) > step.radius)
        {
            status = "Walking to emote location";
            if (!Rs2Player.isMoving()) Rs2Walker.walkTo(step.destination, step.radius);
            delay(1_500);
            return;
        }
        if (Rs2Npc.getNpc("Uri", true) != null)
        {
            long now = System.currentTimeMillis();
            if (now < nextNpcTalkAt) return;
            if (npcTalkAttempts >= 5)
            {
                status = "Uri interaction stalled after 5 attempts; manual review";
                return;
            }
            conversationNpc = "Uri";
            status = "Talking to Uri";
            boolean clicked = Rs2Npc.interact("Uri", "Talk-to");
            npcTalkAttempts++;
            nextNpcTalkAt = now + 5_000L;
            log.info("[KSP Clue] Uri talk | clicked={} attempt={}/5 step={}",
                clicked, npcTalkAttempts, lastStepKey);
            if (clicked) requestClueVerification();
            delay(2_000);
            return;
        }
        status = "Performing " + step.emote;
        if (Rs2Tab.getCurrentTab() != InterfaceTab.EMOTES)
        {
            Rs2Tab.switchToEmotesTab();
            delay(ACTION_GAP);
            return;
        }
        Emote emote = Emote.valueOf(step.emote);
        Widget target = Microbot.getClientThread().runOnClientThreadOptional(() ->
        {
            Widget container = Microbot.getClient().getWidget(WidgetInfo.EMOTE_CONTAINER);
            return findEmoteWidget(container, emote);
        }).orElse(null);
        if (target == null)
        {
            status = "Emote widget not visible: " + step.emote;
            return;
        }
        if (Rs2Widget.clickWidget(target))
        {
            diagnostic("Emote performed: " + step.emote);
            requestClueVerification();
            delay(2_000);
        }
        else
        {
            status = "Unable to click emote";
            delay(ACTION_GAP);
        }
    }

    /** Find emotes through widget label or sprite; never guess widget indices. */
    private Widget findEmoteWidget(Widget w, Emote emote)
    {
        if (w == null || w.isHidden()) return null;
        String expected = emote.getName();
        boolean labelled = expected.equalsIgnoreCase(strip(w.getName()))
                        || expected.equalsIgnoreCase(strip(w.getText()));
        Widget[] children = w.getChildren();
        if (children != null)
            for (Widget c : children)
            {
                Widget result = findEmoteWidget(c, emote);
                if (result != null) return result;
            }
        return (labelled || (emote.hasSprite() && w.getSpriteId() >= 0
                && w.getSpriteId() == emote.getSpriteId())) ? w : null;
    }

    private static String strip(String s)
    { return s == null ? "" : s.replaceAll("<[^>]*>", "").trim(); }

    /**
     * Experimental 5-location device search. Only dig after explicit device
     * shaking. Stop with a visible status on inconclusive responses.
     */
    /**
     * One dialogue controller for ALL supported beginner clue interactions:
     * Reldo, Charlie, anagram/cryptic clue NPCs, and Uri.
     * The handler never takes over random global NPC conversations.
     *
     * True means a clue-related dialogue is active and owns this scheduler
     * tick, regardless of whether an option was actually clicked.
     */
    private boolean handleClueConversation(long now)
    {
        boolean optionsOpen = Rs2Dialogue.hasSelectAnOption();
        boolean canContinue = Rs2Dialogue.hasContinue();
        boolean conversationOpen = optionsOpen || canContinue || Rs2Dialogue.isInDialogue();
        if (!conversationOpen)
        {
            lastConversationFrame = "";
            conversationAttempts = 0;
            nextConversationAt = 0;
            return false;
        }
        if (!isExpectedClueConversation()) return false;

        // Select menus BEFORE Continue, because option menus can be visible
        // while Continue state is also reported by a dialogue widget.
        if (optionsOpen)
        {
            java.util.List<Widget> options = Rs2Dialogue.getDialogueOptions();
            String question = strip(Rs2Dialogue.getQuestion());
            StringBuilder labels = new StringBuilder();
            int chosenIndex = -1;
            int bestScore = 0;
            String chosenText = "";
            for (int i = 0; i < options.size(); i++)
            {
                Widget option = options.get(i);
                String label = option == null ? "" : strip(option.getText());
                if (labels.length() > 0) labels.append(" | ");
                labels.append(i + 1).append(':').append(label);

                int score = scoreClueOption(label, question);
                if (score > bestScore)
                {
                    bestScore = score;
                    chosenIndex = i;
                    chosenText = label;
                }
            }
            String frame = "OPTIONS|" + lastStepKey + "|" + question + "|" + labels;
            logConversationFrame(frame, "question='" + question + "' options=[" + labels + "]");

            if (chosenIndex == -1)
            {
                status = "Clue dialogue: no safe choice (see log)";
                return true; // Never guess / take unrelated options.
            }
            if (now < nextConversationAt) return true;
            if (conversationAttempts >= 4)
            {
                status = "Clue dialogue option not advancing after 4 attempts";
                return true;
            }

            // Alternate between game-bound dialogue hotkeys and direct
            // widget clicks if a menu remains visible after a successful
            // keypress. This catches clients with blocked keyboard events.
            boolean useWidget = conversationAttempts % 2 == 1;
            boolean selected = useWidget
                ? Rs2Widget.clickWidget(options.get(chosenIndex))
                : Rs2Dialogue.keyPressForDialogueOption(chosenIndex + 1);
            if (!selected)
                selected = useWidget
                    ? Rs2Dialogue.keyPressForDialogueOption(chosenIndex + 1)
                    : Rs2Widget.clickWidget(options.get(chosenIndex));
            conversationAttempts++;
            nextConversationAt = now + 2_500L;
            log.info("[KSP Clue] Dialogue selection | step={} npc={} option={}/{} label='{}' method={} success={} attempt={}/4",
                lastStepKey, conversationNpc, chosenIndex + 1, options.size(),
                chosenText, useWidget ? "widget" : "hotkey", selected, conversationAttempts);
            status = selected ? "Clue dialogue: " + chosenText : "Dialogue selection failed: " + chosenText;
            delay(1_100L);
            return true;
        }

        if (canContinue)
        {
            String line = strip(Rs2Dialogue.getDialogueText());
            String frame = "CONTINUE|" + lastStepKey + "|" + line;
            logConversationFrame(frame, "continue='" + line + "'");
            if (now < nextConversationAt) return true;
            if (conversationAttempts >= 4)
            {
                status = "Clue dialogue Continue stalled (see log)";
                return true;
            }
            Rs2Dialogue.clickContinue();
            conversationAttempts++;
            nextConversationAt = now + 1_700L;
            log.info("[KSP Clue] Dialogue continue | step={} npc={} text='{}' attempt={}/4",
                lastStepKey, conversationNpc, line, conversationAttempts);
            status = "Advancing clue NPC dialogue";
            delay(1_100L);
            return true;
        }

        String line = strip(Rs2Dialogue.getDialogueText());
        logConversationFrame("DIALOGUE|" + lastStepKey + "|" + line, "waiting='" + line + "'");
        status = "Waiting for clue dialogue widget";
        delay(900L);
        return true;
    }

    /** Scores only safe answers appropriate to the current clue step. */
    private int scoreClueOption(String visibleText, String visibleQuestion)
    {
        String label = normalizeDialogue(visibleText);
        String question = normalizeDialogue(visibleQuestion);
        if (label.isEmpty()) return 0;

        // Never accept no/cancel/exit, unrelated quests, purchases or travel.
        if (label.startsWith("no ") || label.equals("no")
            || label.contains("don t") || label.contains("do not")
            || label.contains("not interested") || label.contains("never mind")
            || label.contains("not now") || label.contains("cancel")
            || label.contains("leave") || label.contains("buy ")
            || label.contains("sell ") || label.contains("pay ")
            || label.contains("trade ") || label.contains("teleport ")
            || label.contains("travel ") || label.contains("quest"))
            return 0;

        if (step.kind == BeginnerClueCatalog.Kind.HOT_COLD)
        {
            if (label.equals("yes i do") || label.equals("yes i know")
                || label.equals("yes") || label.equals("i do"))
                return 100;
            if (label.contains("strange device") || label.contains("hot and cold")
                || label.contains("clue scroll")) return 95;
            return 0;
        }

        if (step.kind == BeginnerClueCatalog.Kind.CHARLIE
            || (step.kind == BeginnerClueCatalog.Kind.NPC
                && "Charlie the Tramp".equals(step.npc)))
        {
            if (label.contains("give") || label.contains("here you go")
                || label.contains("i have") || label.contains("glad to help"))
                return 100;
        }

        if (label.contains("clue scroll") || label.contains("treasure trail")
            || label.contains("another clue") || label.contains("reward")
            || label.contains("casket"))
            return 95;

        // Generic affirmative answers are allowed only inside the currently
        // handled clue-NPC conversation, not across arbitrary RuneLite chats.
        boolean clueQuestion = question.contains("clue") || question.contains("help")
            || question.contains("item") || question.contains("have ")
            || question.contains("ready") || question.contains("business")
            || question.contains("find") || question.contains("treasure")
            || question.contains("option") || question.isEmpty();

        if (question.contains("buy") || question.contains("sell") || question.contains("pay")
            || question.contains("travel") || question.contains("teleport")
            || question.contains("quest") || question.contains("pass"))
            return 0;

        if (clueQuestion)
        {
            if (label.equals("yes") || label.equals("yes please")
                || label.equals("yes i do") || label.equals("sure")
                || label.equals("of course") || label.equals("okay")
                || label.equals("ok") || label.equals("continue")
                || label.startsWith("sure i ll")
                || label.startsWith("i can help"))
                return 70;
        }
        return 0;
    }

    private static String normalizeDialogue(String raw)
    {
        return strip(raw).toLowerCase(Locale.ROOT)
            .replaceAll("[^a-z0-9]+", " ").trim();
    }

    private boolean isExpectedClueConversation()
    {
        if (step == null) return false;
        WorldPoint where = Rs2Player.getWorldLocation();
        if (where == null) return false;
        if (step.kind == BeginnerClueCatalog.Kind.DIG) return false;
        if (step.kind == BeginnerClueCatalog.Kind.HOT_COLD)
        {
            if (Rs2Inventory.hasItem("Strange device")) return "Reldo".equals(conversationNpc);
            return where.getPlane() == step.destination.getPlane()
                && where.distanceTo2D(step.destination) <= step.radius + 3;
        }
        if (step.kind == BeginnerClueCatalog.Kind.EMOTE)
            return "Uri".equals(conversationNpc)
                || Rs2Npc.getNpc("Uri", true) != null;
        return where.getPlane() == step.destination.getPlane()
            && (where.distanceTo2D(step.destination) <= step.radius + 8
                || step.npc != null && step.npc.equals(conversationNpc));
    }

    private void logConversationFrame(String frame, String detail)
    {
        if (!frame.equals(lastConversationFrame))
        {
            lastConversationFrame = frame;
            conversationAttempts = 0;
            nextConversationAt = 0;
            log.info("[KSP Clue] Dialogue observed | step={} npc={} {}",
                lastStepKey, conversationNpc, detail);
        }
    }

    private void handleHotCold()
    {
        if (!Rs2Inventory.hasItem("Strange device"))
        {
            WorldPoint reldo = step.destination;
            WorldPoint player = Rs2Player.getWorldLocation();
            if (player == null) return;
            if (player.getPlane() != reldo.getPlane() || player.distanceTo2D(reldo) > 4)
            {
                status = "Walking to Reldo for strange device";
                if (!Rs2Player.isMoving())
                {
                    boolean queued = Rs2Walker.walkTo(reldo, 4);
                    diagnostic("Walking to Reldo queued=" + queued + " current=" + player);
                }
                delay(1_500);
                return;
            }

            long now = System.currentTimeMillis();
            // All conversation prompts are resolved by handleClueConversation
            // in tick(); it handles Yes/No, clue options and Continue alike.
            if (Rs2Dialogue.hasSelectAnOption() || Rs2Dialogue.hasContinue() || Rs2Dialogue.isInDialogue())
            {
                handleClueConversation(now);
                return;
            }

            if (now < nextReldoActionAt) return;
            if (reldoAttempts >= 5)
            {
                status = "Reldo interaction failed after 5 attempts - manual review";
                return;
            }
            if (Rs2Npc.getNpc("Reldo", true) == null)
            {
                status = "Reldo not found nearby";
                diagnostic("Reldo NPC unavailable at " + player);
                delay(2_000);
                return;
            }
            // Name-based interaction avoids NPC model binary incompatibility
            // between Microbot-Hub and the 2.6.43 client.
            conversationNpc = "Reldo";
            boolean clicked = Rs2Npc.interact("Reldo", "Talk-to");
            reldoAttempts++;
            nextReldoActionAt = now + RELDO_INTERACT_COOLDOWN_MS;
            log.info("[KSP Clue] Reldo interaction | clicked={} attempt={}/5 position={}",
                clicked, reldoAttempts, player);
            status = clicked ? "Waiting for Reldo to give strange device"
                             : "Reldo click failed; retry cooldown";
            delay(1_500);
            return;
        }
        if (reldoAttempts > 0)
        {
            log.info("[KSP Clue] Strange device obtained from Reldo, beginning hot/cold step");
            reldoAttempts = 0;
            nextReldoActionAt = 0;
        }
        if (Rs2Dialogue.hasSelectAnOption() || Rs2Dialogue.hasContinue() || Rs2Dialogue.isInDialogue())
        {
            handleClueConversation(System.currentTimeMillis());
            return;
        }
        if (hotColdAreaIndex >= BeginnerClueCatalog.HOT_COLD_CENTERS.length)
        {
            status = "Device clues inconclusive: manual review needed";
            return;
        }
        WorldPoint center = BeginnerClueCatalog.HOT_COLD_CENTERS[hotColdAreaIndex];
        WorldPoint player = Rs2Player.getWorldLocation();
        if (player == null) return;
        if (!deviceShaking)
        {
            if (!center.equals(player))
            {
                status = "Probing hot/cold location " + (hotColdAreaIndex+1) + "/5";
                if (!Rs2Player.isMoving()) Rs2Walker.walkTo(center, 0);
                delay(1_500);
                return;
            }
            if (deviceFeedback)
            {
                deviceFeedback = false;
                waitingForDevice = false;
                deviceAttempts = 0;
                hotColdAreaIndex++;
                return;
            }
            if (waitingForDevice && System.currentTimeMillis() - deviceRequestedAt > 7_000L)
                waitingForDevice = false;
            if (!waitingForDevice)
            {
                if (++deviceAttempts > 3)
                {
                    status = "No device feedback; manual review needed";
                    hotColdAreaIndex = BeginnerClueCatalog.HOT_COLD_CENTERS.length;
                    return;
                }
                waitingForDevice = true;
                deviceRequestedAt = System.currentTimeMillis();
                status = "Feeling strange device";
                if (!Rs2Inventory.interact("Strange device", "Feel"))
                {
                    status = "Device interaction unsupported; manual review";
                    hotColdAreaIndex = BeginnerClueCatalog.HOT_COLD_CENTERS.length;
                }
                delay(2_000);
                return;
            }
            status = "Awaiting hot/cold device reading";
            return;
        }
        // RuneLite's HotColdLocation stores the center of the beginner dig
        // area. The surrounding 9x9 is a valid dig region, NOT 81 separate
        // spots to search. Always dig at the center once the device shakes.
        if (hotColdTileIndex >= 3)
        {
            status = "Hot/cold center dig did not advance clue after 3 tries; manual review";
            return;
        }
        // If a successful click has not advanced the clue, retry the same
        // known tile after verification. Never search surrounding tiles.
        if (hotColdTileIndex > 0 && System.currentTimeMillis() - lastHotColdDigAt < 12_000L)
        {
            status = "Waiting for hot/cold clue progress after center dig";
            return;
        }
        if (!center.equals(player))
        {
            status = "Walking to known hot/cold dig center";
            if (!Rs2Player.isMoving()) Rs2Walker.walkTo(center, 0);
            delay(1_500);
            return;
        }
        status = "Digging at known hot/cold center";
        boolean clicked = Rs2Inventory.interact("Spade", "Dig");
        diagnostic("Hot/cold center dig clicked=" + clicked + " tile=" + center);
        if (clicked)
        {
            hotColdTileIndex++;
            lastHotColdDigAt = System.currentTimeMillis();
            requestClueVerification();
            delay(2_000);
        }
        else
        {
            status = "Cannot dig at known hot/cold center";
        }
    }

    private static int itemId(String name)
    {
        switch (name.toLowerCase(Locale.ROOT))
        {
            case "spade": return ItemID.SPADE;
            case "bronze axe": return ItemID.BRONZE_AXE;
            case "chef's hat": return ItemID.CHEFS_HAT;
            case "gold necklace": return ItemID.GOLD_NECKLACE;
            case "gold ring": return ItemID.GOLD_RING;
            case "leather boots": return ItemID.LEATHER_BOOTS;
            case "red cape": return ItemID.RED_CAPE;
            case "pike": return ItemID.PIKE;
            case "trout": return ItemID.TROUT;
            case "leather body": return ItemID.LEATHER_ARMOUR;
            case "leather chaps": return ItemID.LEATHER_CHAPS;
            case "raw herring": return ItemID.RAW_HERRING;
            case "raw trout": return ItemID.RAW_TROUT;
            case "iron ore": return ItemID.IRON_ORE;
            case "iron dagger": return ItemID.IRON_DAGGER;
            default: return -1;
        }
    }

    private void delay(long ms) { nextActionAt = System.currentTimeMillis() + ms; }

    @Override public void shutdown()
    {
        running = false;
        super.shutdown();
        status = "Stopped";
        step = null;
        activePurchaseId = -1;
        bankChecked.clear();
    }

    public String getStatus() { return status; }
    public String getClueName() { return clueName; }
    public String getNeededItem() { return neededItem; }
    public long getCommittedGp() { return committedGp; }
    public long getCompleted() { return completed; }
    public long getRuntimeMs() { return startedAt <= 0 ? 0 : Math.max(0, System.currentTimeMillis() - startedAt); }
}
