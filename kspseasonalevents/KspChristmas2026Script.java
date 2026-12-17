package net.runelite.client.plugins.microbot.kspseasonalevents;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.List;
import java.util.concurrent.TimeUnit;
import javax.inject.Singleton;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.widgets.Widget;
import net.runelite.client.plugins.microbot.Microbot;
import net.runelite.client.plugins.microbot.Script;
import net.runelite.client.plugins.microbot.api.npc.models.Rs2NpcModel;
import net.runelite.client.plugins.microbot.api.tileobject.models.Rs2TileObjectModel;
import net.runelite.client.plugins.microbot.util.dialogues.Rs2Dialogue;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.player.Rs2Player;
import net.runelite.client.plugins.microbot.util.walker.Rs2Walker;

/**
 * Independent, conservative Christmas 2026 workflow.
 * Source: https://oldschool.runescape.wiki/w/2026_Christmas_event
 * The initial walkthrough supplies objectives, not live varbits or lock widgets.
 * Unknown dialogue and unverified outcomes require a player-confirmed checkpoint.
 * No Halloween state, config keys, NPC IDs or handlers are reused.
 */
@Singleton
public final class KspChristmas2026Script extends Script {
    private static final long ACTION_TIMEOUT = 15_000L;
    private static final long WALK_TIMEOUT = 30_000L;
    private static final int ANTI_SANTA_ID = 17006;
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(KspChristmas2026Script.class);
    private static final long DIALOGUE_INTERVAL = 800L;
    private static final String[] LETTERS = {"Letter from Santa", "Santa's letter"};
    private static final String[] BLUE_PRESENTS = {"Blue Christmas present", "Blue present", "Christmas present (blue)"};
    private static final String[] RED_PRESENTS = {"Red Christmas present", "Red present", "Christmas present (red)"};
    private static final String[] YELLOW_PRESENTS = {"Yellow Christmas present", "Yellow present", "Christmas present (yellow)"};
    private static final String[] PRESENTS = {"Christmas present", "Present",
            "Blue Christmas present", "Blue present", "Christmas present (blue)",
            "Red Christmas present", "Red present", "Christmas present (red)",
            "Yellow Christmas present", "Yellow present", "Christmas present (yellow)"};
    private static final String[] DUST = {"Magic dust"};
    private final Set<WorldPoint> decorationTiles = new HashSet<>();

    private volatile KspChristmas2026Step step = KspChristmas2026Step.INTRO;
    private volatile boolean active, paused, review, completed;
    private volatile String status = "Stopped - select current checkpoint and press Start";
    private KspSeasonalEventsConfig config;
    private Runnable completionCallback;
    private long actionAt, lastDialogueAt, missingSince, lastWalkAt;
    private final KspChristmasSearchWatchdog search = new KspChristmasSearchWatchdog(WALK_TIMEOUT);
    private WorldPoint lastSearchPosition;
    private int introTalkAttempts;
    private final KspChristmasConversation conversation = new KspChristmasConversation();
    private final KspChristmasLetter letter = new KspChristmasLetter();
    private final KspChristmasPresentLock presentLock = new KspChristmasPresentLock();
    private long lockVisibleAt;
    private boolean lockLayoutLogged, lockRecognisedLogged, lockConfirmMissingLogged;
    private String lastDialogueText = "";
    private int beforeItems, dialogueClicks;
    private boolean receiptLogged;
    private long nextDustDiagnosticAt;
    private KspChristmasDustTargets.Target pendingDust;
    private WorldPoint pendingTile;
    private boolean exactDecoration;
    private int pendingDecorationId = -1;

    public void setCompletionCallback(Runnable callback) { completionCallback = callback; }
    public boolean isActive() { return active; }
    public boolean isPaused() { return paused; }
    public boolean isReview() { return review; }
    public boolean isCompleted() { return completed; }
    public KspChristmas2026Step getStep() { return step; }
    public String getStatus() { return status; }

    public synchronized boolean start(KspSeasonalEventsConfig configuration, KspChristmas2026Step from) {
        if (active) return true;
        config = configuration;
        step = from == null ? KspChristmas2026Step.INTRO : from;
        active = true;
        paused = review = completed = false;
        decorationTiles.clear();
        resetAttempt();
        mainScheduledFuture = scheduledExecutorService.scheduleWithFixedDelay(
                this::safeTick, 0L, 300L, TimeUnit.MILLISECONDS);
        return true;
    }

    private void resetAttempt() {
        search.reset(System.currentTimeMillis());
        lastSearchPosition = null;
        introTalkAttempts = 0;
        conversation.reset();
        letter.reset();
        presentLock.reset();
        lockVisibleAt = 0L;
        lockLayoutLogged = lockRecognisedLogged = lockConfirmMissingLogged = false;
        lastDialogueText = "";
        actionAt = lastDialogueAt = missingSince = lastWalkAt = 0L;
        beforeItems = dialogueClicks = 0;
        receiptLogged = false;
        nextDustDiagnosticAt = 0L;
        pendingDust = null;
        pendingTile = null;
        exactDecoration = false;
        pendingDecorationId = -1;
        status = step.instruction;
    }

    public synchronized void setPaused(boolean value) {
        if (!active) return;
        paused = value;
        if (value) {
            Rs2Walker.clearWalkingRoute("ksp_christmas_paused");
            status = "Paused - " + step.instruction;
        } else {
            // Resume after review repeats only the same checkpoint; never advances.
            if (review) resetAttempt();
            else {
                search.reset(System.currentTimeMillis());
                conversation.visible();
            }
            review = false;
        }
    }

    /** Explicit checkpoint acknowledgement, never a substitute for the completion scroll. */
    public synchronized void confirmStep() {
        if (!active || !review || !step.allowsManualConfirmation()) return;
        advance("Player verified objective");
    }

    private void advance(String evidence) {
        if (!step.allowsManualConfirmation()) return;
        if (step.kind == KspChristmas2026Step.Kind.DECORATION && pendingTile != null)
            decorationTiles.add(pendingTile);
        Rs2Walker.clearWalkingRoute("ksp_christmas_next");
        KspChristmas2026Step previous = step;
        step = step.next();
        LOG.info("Christmas checkpoint advanced | from={} to={} evidence={}", previous, step, evidence);
        review = paused = false;
        resetAttempt();
        status = evidence + "; " + step.instruction;
    }

    private void needsReview(String reason) {
        review = paused = true;
        Rs2Walker.clearWalkingRoute("ksp_christmas_review");
        status = reason;
        LOG.warn("Christmas review | step={} reason={}", step, reason);
    }

    private synchronized void safeTick() {
        if (!active) return;
        try {
            if (!Microbot.isLoggedIn()) {
                status = "Waiting for login";
                search.reset(System.currentTimeMillis());
                lastSearchPosition = null;
                conversation.reset();
                letter.reset();
                presentLock.reset();
                lockVisibleAt = 0L;
                lockLayoutLogged = lockRecognisedLogged = lockConfirmMissingLogged = false;
                // Do not carry conversation evidence across a logout.
                actionAt = lastDialogueAt = 0L;
                dialogueClicks = introTalkAttempts = 0;
                receiptLogged = false;
                pendingDust = null;
                nextDustDiagnosticAt = 0L;
                return;
            }
            if (step == KspChristmas2026Step.FINAL_TALK && completionVisible()) {
                completed = true;
                paused = review = false;
                status = "Event complete! Completion scroll confirmed.";
                if (completionCallback != null) completionCallback.run();
                return;
            }
            if (!paused && !completed) tick();
        } catch (Exception ex) {
            LOG.warn("Christmas tick failed | step={}", step, ex);
            needsReview("Client API or interface changed: " + ex.getClass().getSimpleName());
        }
    }

    private boolean completionVisible() {
        return Microbot.getClientThread().runOnClientThreadOptional(() -> {
            if (Microbot.getClient() == null) return false;
            Widget widget = Microbot.getClient().getWidget(807, 5);
            return widget != null && !widget.isHidden()
                    && "Event complete!".equalsIgnoreCase(clean(widget.getText()));
        }).orElse(false);
    }

    private static String clean(String value) {
        return value == null ? "" : value.replaceAll("<[^>]*>", "").trim();
    }

    private static boolean named(String name, String... allowed) {
        for (String value : allowed)
            if (value.equalsIgnoreCase(clean(name))) return true;
        return false;
    }

    private WorldPoint anchor() { return new WorldPoint(step.x, step.y, 0); }

    private boolean nearAnchor(WorldPoint point) {
        return point != null && point.distanceTo(anchor()) <= step.radius;
    }

    private static int quantity(String[] names) {
        int count = 0;
        for (String name : names) count += Rs2Inventory.count(name, true);
        return count;
    }

    private static String heldName(String[] names) {
        String found = null;
        for (String name : names) {
            if (Rs2Inventory.count(name, true) <= 0) continue;
            if (found != null) return null;
            found = name;
        }
        return found;
    }

    private String[] observedItems() {
        switch (step) {
            case REPORT_DECORATIONS: return LETTERS;
            case OPEN_PRESENTS: return PRESENTS;
            case DELIVER_ROLAND: return BLUE_PRESENTS;
            case DELIVER_FELIX: return RED_PRESENTS;
            case DELIVER_MADELINE: return YELLOW_PRESENTS;
            case GET_DUST:
            case DUST_FIEND:
            case DUST_SPIDER:
            case DUST_CRAB: return DUST;
            default: return new String[0];
        }
    }

    private boolean receiptConfirmed() {
        if (actionAt == 0L) return false;
        int now = quantity(observedItems());
        switch (step) {
            case REPORT_DECORATIONS:
            case GET_DUST: return now > beforeItems;
            case OPEN_PRESENTS: return now >= beforeItems + 3;
            case DELIVER_ROLAND:
            case DELIVER_FELIX:
            case DELIVER_MADELINE:
            case DUST_FIEND:
            case DUST_SPIDER:
            case DUST_CRAB: return now < beforeItems;
            default: return false;
        }
    }

    private void tickLetter(long now) {
        KspChristmasLetter.Snapshot snapshot = KspChristmasLetter.inspect();
        if (actionAt == 0L) {
            if (snapshot == null) {
                status = "Waiting for letter interface state";
                if (search.expired(now)) needsReview("Letter interface state unavailable; Resume to retry");
                return;
            }
            if (snapshot.uniqueLetter(false) != null
                    || snapshot.hasConfirmedParchmentLayout() && heldName(LETTERS) != null) {
                // Resume with recognisable letter text, or the player-verified
                // parchment layout corroborated by the event letter in inventory.
                letter.readRequested();
                actionAt = now;
                status = "Santa's letter is already open";
            } else {
                if (snapshot.hasReader()) {
                    needsReview("Another or unrecognised document is open; close it and Resume");
                    return;
                }
                String name = heldName(LETTERS);
                if (name == null) {
                    needsReview("Find and read Santa's event letter; its exact item name is unverified");
                    return;
                }
                if (!Rs2Inventory.interact(name, "Read")) {
                    needsReview("Read the event letter manually");
                    return;
                }
                letter.readRequested();
                actionAt = now;
                status = "Reading Santa's letter";
                return;
            }
        }

        KspChristmasLetter.Decision decision = letter.observe(snapshot, now);
        switch (decision) {
            case COMPLETE:
                advance("Santa's letter opened and closed");
                return;
            case CLOSE:
                KspChristmasLetter.Document document = snapshot.get(letter.group());
                LOG.info("Christmas letter close | group={} widget={}", document.group, document.closeId);
                Microbot.getMouse().click(document.closeBounds);
                letter.closeDispatched(now);
                status = "Closing Santa's letter";
                return;
            case REVIEW:
                needsReview("Santa's letter is still open; close it manually and confirm");
                return;
            default:
                status = letter.group() >= 0 ? "Waiting for Santa's letter to close" : "Waiting for Santa's letter to open";
                if (conversation.actionTimedOut(now, actionAt, lastDialogueAt, ACTION_TIMEOUT))
                    needsReview("Letter interface not confirmed | group=" + letter.group()
                            + "; close the letter manually and confirm only after reading");
        }
    }

    /**
     * Handle a visible combination lock before ordinary dialogue or object clicks.
     * Return false when the lock is not visible so the normal box/receipt logic can run.
     */
    private boolean tickPresentLock(long now) {
        KspChristmasPresentLock.Snapshot snapshot = KspChristmasPresentLock.inspect();
        if (snapshot == null || !snapshot.open) return false;
        conversation.visible();
        if (actionAt == 0L) {
            // Recover at the selected checkpoint if the user already opened the lock.
            beforeItems = quantity(PRESENTS);
            actionAt = now;
        }
        if (!snapshot.ready()) {
            // Only a continuous interval of unrecognised layout is a timeout.
            // A long successful series of dial rotations must not consume this budget.
            if (lockVisibleAt == 0L) lockVisibleAt = now;
            status = "Recognising JOLLY lock wheels";
            if (!lockLayoutLogged) {
                LOG.info("Christmas combination lock layout | version={} {}",
                        KspSeasonalEventsPlugin.VERSION, snapshot.diagnostic);
                lockLayoutLogged = true;
            }
            if (now - lockVisibleAt >= ACTION_TIMEOUT)
                needsReview("Unrecognised lock layout; enter JOLLY and confirm after receiving presents");
            return true;
        }
        lockVisibleAt = 0L;
        if (!lockRecognisedLogged) {
            LOG.info("Christmas combination lock recognised | version={} centre={} controlChildren={} confirm={}",
                    KspSeasonalEventsPlugin.VERSION, snapshot.letters,
                    snapshot.controls.stream().map(control -> control == null ? "-" : Integer.toString(control.index))
                            .collect(java.util.stream.Collectors.joining(",")), snapshot.confirm);
            lockRecognisedLogged = true;
        }
        if (KspChristmas2026Step.LOCK_CODE.equals(snapshot.letters) && snapshot.confirm == null
                && !lockConfirmMissingLogged) {
            LOG.info("Christmas combination lock waiting for Confirm | {}", snapshot.diagnostic);
            lockConfirmMissingLogged = true;
        }
        KspChristmasPresentLock.Decision decision = presentLock.decide(snapshot, now);
        switch (decision.kind) {
            case ROTATE:
            case CONFIRM:
                LOG.info("Christmas lock | {} current={} wheel={}", decision.reason, snapshot.letters, decision.wheel);
                Microbot.getMouse().click(decision.bounds);
                presentLock.dispatched(decision, snapshot, now);
                lastDialogueAt = now;
                status = decision.reason + " (" + snapshot.letters + ")";
                break;
            case REVIEW:
                needsReview(decision.reason + "; inspect JOLLY lock and Resume");
                break;
            default:
                status = decision.reason + " (" + snapshot.letters + ")";
        }
        return true;
    }

    private void tick() {
        long now = System.currentTimeMillis();
        boolean inCutscene = Rs2Dialogue.isInCutScene();
        KspChristmasConversation.CutsceneTransition transition = conversation.observeCutscene(inCutscene, now);
        if (transition != KspChristmasConversation.CutsceneTransition.NONE) {
            LOG.info("Christmas cutscene | step={} transition={} version={}",
                    step, transition, KspSeasonalEventsPlugin.VERSION);
            if (transition == KspChristmasConversation.CutsceneTransition.ENDED) {
                // Script movement/search may have been suspended by the cutscene.
                // Allow a fresh interaction timeout and stable closure window.
                search.reset(now);
                lastSearchPosition = null;
                lockVisibleAt = 0L;
            }
        }
        if (step.kind == KspChristmas2026Step.Kind.LETTER) {
            if (inCutscene) {
                status = "Waiting for cutscene";
                return;
            }
            tickLetter(now);
            return;
        }
        if (step.kind == KspChristmas2026Step.Kind.LOCK && !inCutscene
                && tickPresentLock(now)) return;
        boolean choice = Rs2Dialogue.hasSelectAnOption();
        boolean continuation = Rs2Dialogue.hasContinue();
        if (choice || continuation) {
            conversation.visible();
            if (actionAt == 0L) {
                needsReview("Existing dialogue: finish it manually, then confirm or resume");
                return;
            }
            if (now - lastDialogueAt < DIALOGUE_INTERVAL) return;
            if (++dialogueClicks > 30) {
                needsReview("Dialogue did not finish - inspect the current conversation");
                return;
            }
            lastDialogueAt = now;
            if (choice) {
                // A code in an actual option list is safe; a letter-wheel UI is not a text input.
                if (step == KspChristmas2026Step.OPEN_PRESENTS && !inCutscene
                        && Rs2Dialogue.clickOption(KspChristmas2026Step.LOCK_CODE, true)) return;
                LOG.info("Christmas dialogue choice | step={} question={} options={}", step,
                        Rs2Dialogue.getQuestion(), Rs2Dialogue.getDialogueOptions().stream()
                                .map(Widget::getText).collect(java.util.stream.Collectors.toList()));
                needsReview(step == KspChristmas2026Step.OPEN_PRESENTS
                        ? "Unverified lock option - choose manually; lock code is JOLLY"
                        : "Unverified dialogue option - choose manually and confirm objective if completed");
                return;
            }
            String text = clean(Rs2Dialogue.getDialogueText());
            if (!text.equals(lastDialogueText)) {
                LOG.info("Christmas dialogue | step={} text={}", step, text);
                lastDialogueText = text;
            }
            Rs2Dialogue.clickContinue();
            if (conversationOnlyStep()) conversation.continued();
            return;
        }
        if (inCutscene) {
            conversation.visible();
            status = "Waiting for cutscene";
            return;
        }
        // Conversation-only objectives require an observed Continue page and
        // a stable closed dialogue. Give this closure check priority over the
        // ordinary interaction timeout, even if a long cutscene just ended.
        if (actionAt != 0L && conversationOnlyStep() && conversation.hasContinued()) {
            if (conversation.closed(now)) advance("Anti-Santa conversation finished");
            else status = "Waiting for Anti-Santa dialogue and cutscene to settle";
            return;
        }
        WorldPoint player = Rs2Player.getWorldLocation();
        if (player == null) return;
        boolean changedPosition = !player.equals(lastSearchPosition);
        search.observe(now, changedPosition);
        lastSearchPosition = player;
        if (step == KspChristmas2026Step.OPEN_PRESENTS && actionAt == 0L
                && quantity(BLUE_PRESENTS) > 0 && quantity(RED_PRESENTS) > 0 && quantity(YELLOW_PRESENTS) > 0) {
            advance("All three coloured presents already held");
            return;
        }
        if (actionAt != 0L) {
            boolean inventoryReceipt = receiptConfirmed();
            boolean dustDisappeared = step.kind == KspChristmas2026Step.Kind.DUST
                    && KspChristmasDustTargets.disappeared(step, pendingDust);
            boolean receipt = inventoryReceipt || dustDisappeared;
            boolean settled = conversation.receiptClosed(receipt, now);
            if (receipt) {
                if (!receiptLogged) {
                    LOG.info("Christmas receipt observed | step={} version={} before={} after={} minionDisappeared={} awaiting dialogue closure",
                            step, KspSeasonalEventsPlugin.VERSION, beforeItems, quantity(observedItems()), dustDisappeared);
                    receiptLogged = true;
                }
                // Consumption can precede the recipient's first dialogue page.
                // Keep actionAt and this recipient's checkpoint until all pages
                // have been continued and dialogue has remained absent.
                if (settled) advance(inventoryReceipt ? "Inventory change observed and dialogue settled"
                        : "Event minion disappeared from loaded scene after dust use and dialogue settled");
                else status = "Waiting for " + (step.target.isEmpty() ? "event" : step.target)
                        + (inventoryReceipt ? " dialogue to finish after inventory change"
                                : " dialogue to finish after minion disappearance");
                return;
            }
            if (exactDecoration && pendingTile != null && player.distanceTo(pendingTile) <= 6
                    && !Rs2Player.isMoving()) {
                KspChristmasDecorationScene.Observation observation =
                        KspChristmasDecorationScene.observe(pendingTile, pendingDecorationId);
                // Neither a missing object cache entry nor an unavailable scene proves success.
                if (observation != KspChristmasDecorationScene.Observation.NO_ACTION) missingSince = 0L;
                else if (missingSince == 0L) missingSince = now;
                else if (now - missingSince >= 1_200L) {
                    advance("Decoration box interaction no longer available on loaded tile");
                    return;
                }
            } else if (exactDecoration) missingSince = 0L;
            if (step == KspChristmas2026Step.INTRO && lastDialogueAt == 0L
                    && !Rs2Player.isMoving() && conversation.actionTimedOut(now, actionAt, lastDialogueAt, 8_000L)
                    && introTalkAttempts < 3) {
                LOG.info("Christmas Anti-Santa dialogue not observed; retrying attempt {}", introTalkAttempts + 1);
                actionAt = 0L;
                conversation.reset();
                lastDialogueText = "";
                search.reset(now);
                return;
            }
            if (conversation.actionTimedOut(now, actionAt, lastDialogueAt, ACTION_TIMEOUT)) {
                needsReview(step == KspChristmas2026Step.OPEN_PRESENTS
                        ? "Enter J-O-L-L-Y on the visible lock; confirm only after obtaining presents"
                        : "Check the game objective; confirm only if completed, or Resume to retry");
            }
            return;
        }
        if (step.kind == KspChristmas2026Step.Kind.DECORATION || step.kind == KspChristmas2026Step.Kind.LOCK) {
            boolean decoration = step.kind == KspChristmas2026Step.Kind.DECORATION;
            List<Rs2TileObjectModel> candidates = decoration
                    ? KspChristmasDecorationScene.find(step, decorationTiles)
                    : KspChristmasDecorationScene.findPresentBoxes(step, decorationTiles);
            if (candidates.size() > 1) {
                needsReview("Multiple matching boxes; interact with the one at the stated landmark manually");
                return;
            }
            if (candidates.size() == 1) {
                Rs2TileObjectModel target = candidates.get(0);
                if (player.distanceTo(target.getWorldLocation()) > 8) {
                    if (search.expired(now)) {
                        needsReview("No movement toward event box; move closer and Resume");
                        return;
                    }
                    walk(player, target.getWorldLocation(), 5, now);
                    return;
                }
                Rs2Walker.clearWalkingRoute("ksp_christmas_box");
                beforeItems = quantity(observedItems());
                String action = decoration ? KspChristmasDecorationScene.actionFor(target)
                        : KspChristmasDecorationScene.presentActionFor(target);
                if (action == null) {
                    needsReview("Box interaction is no longer available; inspect the target and Resume");
                    return;
                }
                LOG.info("Christmas box action={} | step={} rawObjectId={} tile={} player={}",
                        action, step, target.getId(), target.getWorldLocation(), player);
                if (target.click(action)) {
                    actionAt = now;
                    pendingTile = target.getWorldLocation();
                    exactDecoration = decoration;
                    pendingDecorationId = decoration ? target.getId() : -1;
                    status = decoration ? "Waiting for decoration confirmation" : "Unlock code: JOLLY";
                } else needsReview("Use the " + action + " action on the specified event box manually");
                return;
            }
        } else {
            Rs2NpcModel npc;
            KspChristmasDustTargets.Target dustTarget = null;
            if (step.kind == KspChristmas2026Step.Kind.DUST) {
                KspChristmasDustTargets.Scan dust = KspChristmasDustTargets.inspect(step);
                if (dust.matches.size() > 1) {
                    LOG.warn("Christmas dust target ambiguous | step={} {}", step, dust.diagnostic());
                    needsReview("Multiple matching " + step.target + " NPCs; verify the event minion");
                    return;
                }
                dustTarget = dust.unique();
                npc = dustTarget == null ? null : new Rs2NpcModel(dustTarget.npc);
                if (npc == null && now >= nextDustDiagnosticAt) {
                    LOG.info("Christmas dust target search | step={} version={} {}", step,
                            KspSeasonalEventsPlugin.VERSION, dust.diagnostic());
                    nextDustDiagnosticAt = now + 5_000L;
                }
            } else npc = findNpc();
            if (npc != null) {
                if (player.distanceTo(npc.getWorldLocation()) > 8) {
                    if (search.expired(now)) {
                        needsReview("No movement toward " + step.target + "; move closer and Resume");
                        return;
                    }
                    walk(player, npc.getWorldLocation(), 5, now);
                    return;
                }
                Rs2Walker.clearWalkingRoute("ksp_christmas_npc");
                beforeItems = quantity(observedItems());
                boolean clicked;
                if (step.kind == KspChristmas2026Step.Kind.DUST || step.kind == KspChristmas2026Step.Kind.GIFT) {
                    String name = heldName(step.kind == KspChristmas2026Step.Kind.DUST ? DUST : observedItems());
                    if (name == null) {
                        needsReview(step.kind == KspChristmas2026Step.Kind.DUST
                                ? "Magic dust is missing or its item name is unverified"
                                : "Correct coloured present is missing or its item name is unverified");
                        return;
                    }
                    var item = Rs2Inventory.get(name, true);
                    if (item != null) {
                        LOG.info("Christmas use item | step={} npcId={} item={} itemId={} tile={} player={}",
                                step, npc.getId(), name, item.getId(), npc.getWorldLocation(), player);
                    }
                    clicked = item != null && Rs2Inventory.useItemOnNpc(item.getId(),
                            new net.runelite.client.plugins.microbot.util.npc.Rs2NpcModel(npc.getNpc()));
                } else {
                    LOG.info("Christmas Talk-to | step={} npcId={} tile={} player={}",
                            step, npc.getId(), npc.getWorldLocation(), player);
                    if (step == KspChristmas2026Step.INTRO) introTalkAttempts++;
                    clicked = npc.click("Talk-to");
                }
                if (clicked) {
                    actionAt = now;
                    pendingDust = dustTarget;
                    status = "Waiting for " + step.target + " interaction";
                } else needsReview("Interact with " + step.target + " manually, then verify the objective");
                return;
            }
        }
        // Resolve loaded targets before deciding whether the search has stalled.
        if (search.expired(now)) {
            needsReview("No target or travel progress for 30 seconds; move near "
                    + (step == KspChristmas2026Step.INTRO ? "Anti-Santa (17006)" : step.instruction)
                    + " and Resume");
            return;
        }
        if (player.distanceTo(anchor()) > 5) walk(player, anchor(), 4, now);
        else status = step == KspChristmas2026Step.INTRO
                ? "Looking for Anti-Santa (17006)"
                : step.kind == KspChristmas2026Step.Kind.DECORATION
                    ? "Looking for " + step.instruction + " near " + anchor()
                    : step.kind == KspChristmas2026Step.Kind.LOCK
                    ? "Looking for the Box of presents near Horvik's fountain"
                    : step.kind == KspChristmas2026Step.Kind.DUST
                        ? "Looking for " + step.target + " near " + anchor()
                        : "Looking for the exact event target near its Wiki landmark";
    }

    private boolean conversationOnlyStep() {
        return step == KspChristmas2026Step.INTRO || step == KspChristmas2026Step.MEET_SOUTHEAST
                || step == KspChristmas2026Step.TALK_AFTER_PRESENTS;
    }

    private Rs2NpcModel findNpc() {
        if (step == KspChristmas2026Step.INTRO) {
            // Live-confirmed starter identity; do not reject it due to an approximate Wiki anchor.
            return Microbot.getRs2NpcCache().query()
                    .where(n -> n != null && n.getId() == ANTI_SANTA_ID && n.getWorldLocation() != null)
                    .nearestOnClientThread();
        }
        if ("Anti-Santa".equals(step.target)) {
            Rs2NpcModel known = Microbot.getRs2NpcCache().query()
                    .where(n -> n != null && n.getId() == ANTI_SANTA_ID && nearAnchor(n.getWorldLocation()))
                    .nearestOnClientThread();
            if (known != null) return known;
        }
        // Later forms have not been verified by ID; keep their stage-specific name/location guard.
        return Microbot.getRs2NpcCache().query().withName(step.target)
                .where(n -> nearAnchor(n.getWorldLocation())).nearestOnClientThread();
    }

    private void walk(WorldPoint player, WorldPoint destination, int distance, long now) {
        if (player.distanceTo(destination) <= distance) return;
        if (!config.walkToEvent()) {
            needsReview("Travel disabled - walk to the stated landmark manually and Resume");
            return;
        }
        if (!Rs2Player.isMoving() && now - lastWalkAt >= 8_000L) {
            lastWalkAt = now;
            Rs2Walker.walkTo(destination, distance);
        }
        status = step.kind == KspChristmas2026Step.Kind.DECORATION
                ? "Traveling to decoration landmark " + anchor() : "Traveling to approximate Wiki landmark";
    }

    @Override public synchronized void shutdown() {
        active = paused = review = false;
        Rs2Walker.clearWalkingRoute("ksp_christmas_stopped");
        super.shutdown();
        if (!completed) status = "Stopped - select the current checkpoint before restarting";
    }
}
