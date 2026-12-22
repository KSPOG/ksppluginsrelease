package net.runelite.client.plugins.microbot.kspbankseller;

import net.runelite.client.plugins.microbot.kspsupport.KspGePrices;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.BooleanSupplier;
import net.runelite.api.widgets.Widget;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.grandexchange.Rs2GrandExchange;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.inventory.Rs2ItemModel;
import net.runelite.client.plugins.microbot.util.keyboard.Rs2Keyboard;
import net.runelite.client.plugins.microbot.util.widget.Rs2Widget;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Multiple owned offers; one verified irreversible action at a time. Never edits or cancels unmanaged offers. */
final class BankSellerEngine implements AutoCloseable {
    private static final Logger LOG = LoggerFactory.getLogger(BankSellerEngine.class);
    private final BankSellerConfig config;
    private final BankSellerClient client;
    private final SaleJournal journal;
    private final CopilotPriceFeed feed = new CopilotPriceFeed();
    private final Set<Integer> cancelled = new HashSet<>();
    private final Map<Integer,Integer> submitRetries = new HashMap<>();
    private boolean lastPopup, lastLowPriceWarning;
    private final SaleRecovery recovery = new SaleRecovery();
    private long nextCollectRetry, nextWarningRetry;
    private volatile boolean running = true;
    private boolean loaded, blocked;
    private int closedBankEpoch = -1;
    private String bankAccount;
    private int bankWorld;
    private final Map<Integer, SaleJournal.Entry> records = new TreeMap<>();
    // Worker-only pointer to the specific entry being reconciled, submitted or collected.
    private SaleJournal.Entry entry;
    private long nextScan;
    private long units, proceeds;
    private volatile Display display = new Display("Initialising", "", 0, 0, 0, 0, 0, 0);

    static final class Display {
        final String status, item;
        final int quantity, queued, active;
        final long price, sold, gp;
        Display(String status, String item, int quantity, long price, long sold, long gp, int queued, int active) {
            this.status = status; this.item = item; this.quantity = quantity;
            this.price = price; this.sold = sold; this.gp = gp; this.queued = queued; this.active = active;
        }
    }

    BankSellerEngine(BankSellerConfig config, BankSellerClient client, SaleJournal journal) {
        this.config = config; this.client = client; this.journal = journal;
    }

    Display display() { return display; }

    private KspGePrices.PriceSource priceSource() { return KspGePrices.selected(config.priceSource()); }
    private boolean priceAuthorized() { return !priceSource().usesCopilot() || config.publicFeedEnabled(); }
    private boolean authorized() { return running && !Thread.currentThread().isInterrupted()
            && priceAuthorized() && config.executeSales(); }

    void tick() {
        if (!running) return;
        try {
            if (!loaded) {
                if (!authorized()) { status("Enable public data and automatic selling"); return; }
                if (!journal.acquire()) { status("Another Bank Seller instance is active"); return; }
                for (SaleJournal.Entry e : journal.loadAll()) records.put(e.id, e);
                loaded = true;
            }
            BankSellerClient.View v = client.read(false);
            feed.tick(authorized() && priceSource().usesCopilot() && !blocked && v != null && v.usable && v.nearGe);
            if (blocked) return;
            if (!authorized()) { status("Enable public data and automatic selling"); return; }
            if (v == null || !v.usable) { status("Waiting for a safe, supported world"); return; }
            if (!v.nearGe) { status("Start at the Grand Exchange bank"); return; }
            if (v.pin) { status("Unlock bank manually"); return; }
            if (records.values().stream().anyMatch(e -> !v.same(e))) { status("Return to the recorded account and world"); return; }
            if (!v.inventoryReady) { status("Waiting for inventory"); return; }
            if (lastPopup != v.gePopup || lastLowPriceWarning != v.lowPriceWarning) {
                LOG.info("KSP Bank Seller: GE popup active={} lowPrice={} setup={} item={} slot={} quantity={} price={}",
                        v.gePopup, v.lowPriceWarning, v.setup, v.selectedId, v.slot, v.quantity, v.price);
                lastPopup = v.gePopup; lastLowPriceWarning = v.lowPriceWarning;
            }
            if (!v.bankOpen) closedBankEpoch = v.bankEpoch;
            if (!v.sameAccount(bankAccount, bankWorld)) {
                bankAccount = v.account; bankWorld = v.world; closedBankEpoch = v.bankEpoch;
                // The first bank opening must be new for this session, not a stale cached container.
                if (v.bankOpen && records.isEmpty() && !v.prompt) { Rs2Bank.closeBank(); return; }
            }
            dispatch(v);
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        } catch (Exception failure) {
            if (running) {
                LOG.warn("Bank seller stopped safely", failure);
                block("Manual review: " + failure.getClass().getSimpleName());
            }
        }
    }

    private SaleJournal.Entry first(SaleJournal.Phase phase) {
        return records.values().stream().filter(e -> e.phase == phase).findFirst().orElse(null);
    }

    private int availableSlot(BankSellerClient.View view) {
        return SaleBatch.nextSlot(view, records.values(), config.maxConcurrentOffers());
    }

    private void dispatch(BankSellerClient.View v) throws IOException, InterruptedException {
        // Reconcile any previously dispatched action before authorizing a different one.
        for (SaleJournal.Phase phase : new SaleJournal.Phase[]{
                SaleJournal.Phase.WITHDRAW, SaleJournal.Phase.SUBMIT, SaleJournal.Phase.COLLECT, SaleJournal.Phase.COLLECT_WATCH}) {
            entry = first(phase);
            if (entry == null) continue;
            switch (phase) {
                case WITHDRAW: reconcileWithdraw(v); break;
                case SUBMIT: reconcileSubmit(v); break;
                case COLLECT: case COLLECT_WATCH: reconcileCollect(v); break;
                default: throw new IllegalStateException("Unexpected recovery phase");
            }
            return;
        }

        // An unknown or manually opened GE modal must not receive inventory/price/collect clicks.
        if (v.gePopup) { status("Resolve unrelated GE warning; queue preserved"); return; }
        SaleJournal.Entry terminal = null;
        for (SaleJournal.Entry e : List.copyOf(records.values())) {
            if (e.phase != SaleJournal.Phase.HELD && e.phase != SaleJournal.Phase.QUEUED
                    && e.phase != SaleJournal.Phase.LIVE) continue;
            SaleRecovery.Decision decision = recovery.inspect(v,e,System.nanoTime());
            if (decision == SaleRecovery.Decision.RETIRE) {
                retire(e, v, "Stale " + e.phase + " record");
                return;
            }
            if (decision != SaleRecovery.Decision.VALID) {
                entry = e; status("Rechecking " + e.name + " before continuing"); return;
            }
            if (e.phase == SaleJournal.Phase.LIVE && v.offer(e.slot).terminal() && terminal == null) terminal = e;
        }
        boolean externalTerminal = config.collectUnmanagedOffers()
                && !SaleCollection.externalTerminalSlots(v, records.values()).isEmpty();

        // Fill a whole inventory trip, regardless of how many GE slots are free.
        entry = first(SaleJournal.Phase.HELD);
        if (entry != null) {
            if (v.bankOpen && freshBank(v) && SaleBatch.canQueue(v, records.values()) && !v.prompt
                    && (priceSource().usesReference() || priceSource().usesWiki() || feed.current(now()) != null)) scan(v);
            else beginDrain();
            return;
        }

        // A persistent drain phase prevents refilling early even if the bank is
        // reopened or the plugin restarts while the previous queue still exists.
        entry = first(SaleJournal.Phase.QUEUED);
        if (entry != null) {
            if (v.bankOpen) {
                if (!v.prompt && authorized()) Rs2Bank.closeBank();
                status("Inventory batch ready; closing bank");
                return;
            }
            if (v.setup) {
                SaleJournal.Entry draft = records.values().stream().filter(e -> e.phase == SaleJournal.Phase.QUEUED
                        && (v.selectedId == e.id || v.selectedId == e.rawId)).findFirst().orElse(null);
                if (draft == null || v.slot < 1 || v.slot > v.capacity || !v.draft(draft.slot(v.slot - 1))) {
                    status("Close unrelated GE draft; queued items preserved"); return;
                }
                entry = draft;
                sell(v);
                return;
            }
            if (!v.geOpen) {
                if (!v.prompt && authorized()) Rs2GrandExchange.openExchange();
                status("Opening GE to continue inventory queue"); return;
            }
            int slot = availableSlot(v);
            if (slot < 0) {
                if (terminal != null || externalTerminal) { entry = terminal; observe(v); return; }
                status("Inventory queue waiting for free GE slots"); return;
            }
            // Do not let a single temporarily stale quote prevent another queued item selling.
            SaleJournal.Entry candidate = null;
            long bestValue = -1;
            for (SaleJournal.Entry e : records.values()) if (e.phase == SaleJournal.Phase.QUEUED) {
                long price = liveQuote(e.id), value = price * e.quantity;
                if (price > 0 && value <= Integer.MAX_VALUE && (candidate == null || value > bestValue)) {
                    candidate = e; bestValue = value;
                }
            }
            if (candidate == null) {
                if (terminal != null || externalTerminal) { entry = terminal; observe(v); return; }
                status("Queued inventory waiting for fresh sell prices"); return;
            }
            entry = candidate;
            sell(v);
            return;
        }

        if (terminal != null || externalTerminal) { entry = terminal; observe(v); return; }
        entry = null;
        if (SaleBatch.canQueue(v, records.values()) && System.nanoTime() >= nextScan) { scan(v); return; }
        if (!records.isEmpty()) status("Waiting for " + records.size() + " active sell offer(s)");
        else if (v.free == 0) status("Free at least one inventory space");
    }

    private void beginDrain() throws IOException {
        List<SaleJournal.Entry> next = new ArrayList<>();
        for (SaleJournal.Entry e : records.values())
            next.add(e.phase == SaleJournal.Phase.HELD ? e.phase(SaleJournal.Phase.QUEUED).slot(-1) : e);
        replaceRecords(next);
        entry = first(SaleJournal.Phase.QUEUED);
        status("Inventory batch ready; selling queued stacks");
    }

    private void scan(BankSellerClient.View v) throws IOException, InterruptedException {
        long now = now();
        CopilotPriceFeed.View data = feed.current(now);
        // A missing public stream is not a reason to block a fresh verified Wiki quote.
        if (!SaleBatch.canQueue(v, records.values())) {
            if (first(SaleJournal.Phase.HELD) != null) beginDrain();
            else status("Free at least one inventory space");
            return;
        }
        if (v.prompt || v.setup) { status("Close unrelated GE offer or prompt"); return; }
        if (v.detail) { if (authorized()) Rs2GrandExchange.backToOverview(); return; }
        if (v.free == 0) { status("Free at least one inventory space"); return; }
        if (v.geOpen) {
            status("Opening bank");
            if (authorized()) Rs2GrandExchange.closeExchange();
            return;
        }
        if (!v.bankOpen) {
            status("Opening bank");
            if (authorized()) Rs2Bank.openBank();
            return;
        }
        if (!freshBank(v)) { status("Waiting for fresh bank container"); return; }
        BankSellerClient.View bank = client.read(true);
        if (!safe(bank) || !freshBank(bank) || bank.prompt || !bank.sameAccount(v.account, v.world)) return;
        Set<String> exclusions = SalePolicy.exclusions(config.excludeItems());
        Set<Integer> occupied = SaleBatch.occupied(bank, records.values());
        SalePolicy.Plan best = null;
        for (SalePolicy.Stock s : bank.stock) {
            if (cancelled.contains(s.id) || SaleBatch.conflicts(records.values(), s)) continue;
            long price = quote(data, s.id, now);
            SalePolicy.Plan p = SalePolicy.plan(s, bank.members, exclusions, occupied, bank.inventory,
                    bank.free, config.keepEach(), config.maxBatch(), price);
            if (p != null && (best == null || p.value() > best.value()
                    || p.value() == best.value() && p.stock.id < best.stock.id)) best = p;
        }
        if (best == null) {
            if (first(SaleJournal.Phase.HELD) != null) { beginDrain(); return; }
            status(config.keepEach() > 0 ? "Set keep per item to 0 for Withdraw-All" : "No eligible whole bank stack with a fresh quote"); nextScan = System.nanoTime() + 10_000_000_000L; return;
        }
        SalePolicy.Plan plan = best;
        if (!bank.noteMode) {
            status("Selecting withdraw as note");
            if (!authorized()) return;
            Widget modeButton = client.withdrawNoteButton();
            if (modeButton != null) Rs2Widget.clickWidget(modeButton);
            else Rs2Bank.setWithdrawAsNote();
            BankSellerClient.View selected = await(x -> x.bankOpen && x.noteMode
                    && x.sameAccount(bank.account, bank.world), 4000);
            if (selected == null && authorized()) block("Withdraw-as-note mode not verified; no items withdrawn");
            return;
        }
        BankSellerClient.View live = client.read(true);
        if (!safe(live) || !freshBank(live) || !live.sameAccount(bank.account, bank.world) || live.prompt
                || !live.noteMode || live.bankCount(plan.stock.id) != plan.stock.count) return;
        SalePolicy.Stock verified = live.stock.stream().filter(s -> s.id == plan.stock.id).findFirst().orElse(null);
        SalePolicy.Plan recheck = SalePolicy.plan(verified, live.members, SalePolicy.exclusions(config.excludeItems()),
                SaleBatch.occupied(live, records.values()), live.inventory, live.free, config.keepEach(), config.maxBatch(), liveQuote(plan.stock.id));
        if (recheck == null || !SaleBatch.canQueue(live, records.values()) || recheck.quantity != plan.quantity || recheck.price != plan.price
                || recheck.stock.rawId != plan.stock.rawId || recheck.stock.noted != plan.stock.noted) return;
        SaleJournal.Entry pending = new SaleJournal.Entry(live.account, plan.stock.name, live.world, plan.stock.id,
                plan.stock.rawId, plan.quantity, -1, plan.stock.count, plan.price, SaleJournal.Phase.WITHDRAW, 0, 0);
        save(pending);
        status(plan.stock.noted ? "Withdrawing noted stack" : "Withdrawing native stack in note mode");
        BankSellerClient.View beforeClick = client.read(true);
        if (!safe(beforeClick) || !freshBank(beforeClick) || !beforeClick.same(pending) || beforeClick.prompt
                || !beforeClick.noteMode || beforeClick.bankCount(pending.id) != pending.before
                || !beforeClick.absent(pending)
                || beforeClick.occupied.contains(pending.id) || liveQuote(pending.id) != pending.price
                || !client.stillEligible(pending, SalePolicy.exclusions(config.excludeItems()))
                || beforeClick.free < 1
                || pending.quantity != pending.before || config.keepEach() > 0
                || pending.quantity > Math.max(1, config.maxBatch())) {
            // The journal is retained on uncertainty; nothing is dispatched.
            status("Withdrawal guard changed; rechecking"); return;
        }
        if (!authorized()) return;
        // Verify the exact cached bank row before using the SDK's Withdraw-All action.
        // Do not call Withdraw-All on a linked-ID/name fallback or use Withdraw-X.
        Rs2ItemModel row = Rs2Bank.get(item -> item.getId() == pending.id && item.getQuantity() == pending.quantity);
        if (row == null || !Rs2Bank.hasWithdrawAsNote() || !authorized()) {
            status("Exact bank stack or note mode changed; rechecking"); return;
        }
        Rs2Bank.withdrawAll(pending.id);
        BankSellerClient.View receipt = await(x -> x.same(pending) && x.bankOpen && x.held(pending)
                && x.bankCount(pending.id) == 0 && x.bankEpoch > live.bankEpoch, 8000);
        if (receipt == null) { if (authorized()) status("Withdrawal not proven; reconciling"); return; }
        save(pending.phase(SaleJournal.Phase.HELD).slot(-1));
    }

    private boolean freshBank(BankSellerClient.View v) {
        return v.bankOpen && closedBankEpoch >= 0 && v.bankEpoch > closedBankEpoch
                && Rs2Bank.verifyBankMirrorAfterOpen(false, closedBankEpoch);
    }

    private void reconcileWithdraw(BankSellerClient.View v) throws IOException {
        // Restart only advances on both exact receipts. A zero/partial/uncertain withdrawal is never repeated.
        if (v.bankOpen && freshBank(v) && v.held(entry) && v.bankCount(entry.id) == entry.before - entry.quantity) {
            save(entry.phase(SaleJournal.Phase.HELD).slot(-1)); return;
        }
        if (!v.bankOpen && !v.geOpen && v.held(entry) && !v.prompt) {
            status("Reopening bank to verify pending withdrawal");
            if (authorized()) Rs2Bank.openBank();
            return;
        }
        if (v.bankOpen && v.held(entry) && !freshBank(v) && !v.prompt) {
            status("Refreshing bank receipt");
            if (authorized()) Rs2Bank.closeBank();
            return;
        }
        if (v.prompt || v.geOpen) { status("Close unexpected interface to review withdrawal"); return; }
        if (!v.bankOpen) {
            if (authorized()) Rs2Bank.openBank();
            return;
        }
        if (!freshBank(v)) {
            if (authorized()) Rs2Bank.closeBank();
            return;
        }
        if (recovery.confirm(entry.id, "withdraw:" + SaleRecovery.stableKey(v,entry)
                + " bank=" + v.bankCount(entry.id), System.nanoTime())) {
            retire(entry, v, "Unproven withdrawal; leaving remaining stock untouched");
        } else status("Rechecking interrupted withdrawal");
    }

    private void sell(BankSellerClient.View v) throws IOException, InterruptedException {
        SaleJournal.Entry held = entry;
        if (held.phase != SaleJournal.Phase.QUEUED || !v.held(held)) { block("Queued inventory changed; no offer submitted"); return; }
        if (!client.stillEligible(held, SalePolicy.exclusions(config.excludeItems()))) { block("Item no longer eligible or now protected"); return; }
        if (v.occupied.contains(held.id) || v.occupied.contains(held.rawId)) {
            block("Item already has a GE offer"); return;
        }
        long price = liveQuote(held.id);
        if (price == 0 || price * held.quantity > Integer.MAX_VALUE) { status("Waiting for a fresh valid sell price"); return; }
        if (v.bankOpen) {
            status("Closing bank");
            if (authorized() && !v.prompt) Rs2Bank.closeBank();
            return;
        }
        if (!v.geOpen) {
            status("Opening Grand Exchange");
            if (authorized() && !v.prompt) Rs2GrandExchange.openExchange();
            return;
        }
        if (v.prompt) { block("Unexpected GE input; no offer submitted"); return; }
        if (v.detail) { if (authorized()) Rs2GrandExchange.backToOverview(); return; }

        int freeSlot = availableSlot(v);
        if (freeSlot < 0) { status("Inventory queue waiting for free GE slots"); return; }
        int targetSlot = v.setup ? v.slot - 1 : freeSlot;
        if (targetSlot < 0 || targetSlot >= v.capacity || v.offer(targetSlot) == null || !v.offer(targetSlot).empty()) {
            status("Inventory queue waiting for free GE slots"); return;
        }
        if (v.setup && !v.draft(held.slot(targetSlot))) {
            block("Unexpected GE draft; no queued item submitted"); return;
        }

        // Allocate a real GE slot only at listing time. Release any stale draft
        // assignment first, then persist the selected exact item and slot.
        List<SaleJournal.Entry> next = new ArrayList<>();
        SaleJournal.Entry assigned = held.price(price).slot(targetSlot);
        for (SaleJournal.Entry queued : records.values()) {
            if (queued.id == assigned.id) next.add(assigned);
            else if (queued.phase == SaleJournal.Phase.QUEUED && queued.slot >= 0) next.add(queued.slot(-1));
            else next.add(queued);
        }
        replaceRecords(next);
        entry = assigned;
        final SaleJournal.Entry e = assigned;
        if (!v.setup) {
            BankSellerClient.View beforeOffer = client.read(false);
            if (!safe(beforeOffer) || !beforeOffer.same(e) || !beforeOffer.overview()
                    || !beforeOffer.held(e) || availableSlot(beforeOffer) != e.slot
                    || beforeOffer.occupied.contains(e.id)) {
                status("Free slot changed; rechecking queue"); return;
            }
            status("Selecting exact inventory item");
            if (!authorized()) return;
            Rs2Inventory.interact(Rs2Inventory.get(item -> item.getId() == e.rawId), "Offer");
            v = await(x -> x.draft(e), 8000);
            if (v == null) { if (authorized()) block("Sell widget/item/slot not verified"); return; }
        }
        if (!v.draft(e)) { block("Unexpected sell widget; no offer submitted"); return; }
        status("Setting sell quantity and price");
        if (!setField(e, BankSellerClient.QUANTITY_CHILD, BankSellerClient.QUANTITY_PROMPT, e.quantity, true)
                || !setField(e, BankSellerClient.PRICE_CHILD, BankSellerClient.PRICE_PROMPT, e.price, false)) {
            if (authorized()) block("GE quantity or price input was not verified");
            return;
        }
        BankSellerClient.View confirmed = client.read(false);
        if (!safe(confirmed) || !confirmed.draft(e) || (confirmed.prompt || confirmed.gePopup) || confirmed.quantity != e.quantity
                || confirmed.price != e.price || !client.stillEligible(e, SalePolicy.exclusions(config.excludeItems()))) {
            block("Offer details changed; no confirmation"); return;
        }
        if (liveQuote(e.id) != e.price) { status("Quote changed; refreshing before confirmation"); return; }
        Widget confirmation = client.button(e, BankSellerClient.CONFIRM_CHILD);
        if (confirmation == null) { block("Confirm widget not verified"); return; }
        save(e.phase(SaleJournal.Phase.SUBMIT));
        status("Submitting verified sell offer");
        if (!authorized()) return;
        // Re-read after the journal write, before the irreversible click.
        confirmed = client.read(false);
        if (!safe(confirmed) || !confirmed.draft(e) || (confirmed.prompt || confirmed.gePopup) || confirmed.quantity != e.quantity
                || confirmed.price != e.price || liveQuote(e.id) != e.price
                || !client.stillEligible(e, SalePolicy.exclusions(config.excludeItems()))) {
            status("Confirmation guard changed; reconciling"); return;
        }
        confirmation = client.button(e, BankSellerClient.CONFIRM_CHILD);
        if (confirmation == null || !authorized()) { status("Confirmation unavailable; reconciling"); return; }
        Rs2Widget.clickWidget(confirmation);
        BankSellerClient.View result = await(x -> submitted(x,e) || x.gePopup, 10000);
        if (result == null) { if (authorized()) status("Offer not proven; reconciling"); return; }
        if (submitted(result,e)) { submitRetries.remove(e.id); save(e.phase(SaleJournal.Phase.LIVE)); }
        else reconcileSubmit(result);
    }

    private boolean setField(SaleJournal.Entry e, int child, String prompt, long value, boolean quantity)
            throws InterruptedException {
        BankSellerClient.View v = client.read(false);
        if (!safe(v) || !v.draft(e) || v.prompt || v.gePopup) return false;
        if ((quantity ? v.quantity : v.price) == value) return true;
        Widget button = client.button(e, child);
        if (button == null || !authorized()) return false;
        Rs2Widget.clickWidget(button);
        if (await(x -> x.draft(e) && prompt.equals(x.promptText), 5000) == null) return false;
        if (!client.fill(e, prompt, value, this::authorized) || !authorized()) return false;
        v = client.read(false);
        if (!safe(v) || !v.draft(e) || !prompt.equals(v.promptText)) return false;
        Rs2Keyboard.enter();
        return await(x -> x.draft(e) && !x.prompt && (quantity ? x.quantity : x.price) == value, 5000) != null;
    }

    private static boolean submitted(BankSellerClient.View v, SaleJournal.Entry e) {
        return v != null && v.same(e) && v.absent(e) && v.offer(e.slot) != null && v.offer(e.slot).owns(e);
    }

    private void reconcileSubmit(BankSellerClient.View v) throws IOException, InterruptedException {
        if (submitted(v,entry)) {
            recovery.clear(entry.id); submitRetries.remove(entry.id); save(entry.phase(SaleJournal.Phase.LIVE)); return;
        }
        // The original Confirm click may have opened a modal rather than submitted the offer.
        // This branch also handles a pending SUBMIT loaded from v0.0.5.
        if (v.gePopup) { handlePriceWarning(v); return; }
        if (v.offers.size() < v.capacity || v.prompt) { status("Waiting for interrupted offer state"); return; }
        if (!recovery.confirm(entry.id, "submit:" + SaleRecovery.stableKey(v,entry), System.nanoTime())) {
            status("Rechecking interrupted offer"); return;
        }
        // Never repeat an unproven submission. Discard only its own draft, if still visible.
        if (v.setup && (v.selectedId == entry.id || v.selectedId == entry.rawId)) {
            if (authorized()) Rs2GrandExchange.closeExchange();
            return;
        }
        // The exact full noted stack can still be present after an interrupted Confirm.
        // Requeue only on a stable, complete snapshot proving its original slot is empty
        // and no matching item is listed anywhere. Limit retries to prevent a bad widget loop.
        if (SaleRecovery.canRequeueSubmit(v,entry) && submitRetries.getOrDefault(entry.id,0) < 2
                && client.stillEligible(entry, SalePolicy.exclusions(config.excludeItems()))) {
            SaleJournal.Entry pending = entry;
            submitRetries.merge(pending.id, 1, Integer::sum);
            recovery.clear(pending.id);
            save(pending.phase(SaleJournal.Phase.QUEUED).slot(-1));
            LOG.info("KSP Bank Seller: requeued unsubmitted {} (attempt {})", pending.name, submitRetries.get(pending.id));
            status("Retrying verified held stack"); return;
        }
        retire(entry, v, "Unproven submission; no duplicate offer");
    }

    private void handlePriceWarning(BankSellerClient.View v) throws IOException, InterruptedException {
        final SaleJournal.Entry pending = entry;
        recovery.clear(pending.id);
        if (!GePriceWarning.matches(v,pending)) {
            status("Unverified GE warning; no automatic confirmation"); return;
        }
        if (System.nanoTime() < nextWarningRetry) {
            status("Waiting for price-warning response"); return;
        }
        // A quote can change while the warning is open, especially after hot reload.
        // Decline a stale/changed price and requeue only after No is proven, rather than selling at it.
        final boolean accept = GePriceWarning.acceptPrice(pending, liveQuote(pending.id),
                client.stillEligible(pending, SalePolicy.exclusions(config.excludeItems())));
        BooleanSupplier permitted = () -> authorized()
                && (!accept || (liveQuote(pending.id) == pending.price
                    && client.stillEligible(pending, SalePolicy.exclusions(config.excludeItems()))));
        status(accept ? "Confirming verified low-price warning" : "Declining outdated sell price");
        nextWarningRetry = System.nanoTime() + 3_000_000_000L;
        if (!client.respondToPriceWarning(pending,accept,permitted)) {
            status("Price warning changed; rechecking"); return;
        }
        BankSellerClient.View result = await(x -> submitted(x,pending)
                || (!x.gePopup && !x.prompt && x.draft(pending)), 6000);
        if (submitted(result,pending)) {
            submitRetries.remove(pending.id);
            save(pending.phase(SaleJournal.Phase.LIVE));
            status("Sell offer confirmed; continuing queue"); return;
        }
        if (!accept && result != null && !result.gePopup && !result.prompt && result.draft(pending)) {
            // No has returned the exact held stack to an unsubmitted draft.
            if (!client.stillEligible(pending, SalePolicy.exclusions(config.excludeItems()))) {
                if (authorized()) Rs2GrandExchange.closeExchange();
                retire(pending, result, "Item no longer eligible after declining warning"); return;
            }
            save(pending.phase(SaleJournal.Phase.QUEUED));
            status("Refreshing price before selling"); return;
        }
        // A still-visible warning can be retried only after the cooldown and all modal/draft
        // guards pass again; an empty/changed slot is reconciled, never blindly resubmitted.
        status("Rechecking price-warning receipt");
    }

    private void observe(BankSellerClient.View v) throws IOException, InterruptedException {
        if (System.nanoTime() < nextCollectRetry) { status("Waiting to retry GE collection"); return; }
        if (v.prompt || v.setup) { status("Close unrelated prompt or offer editor"); return; }
        if (v.bankOpen) { if (authorized()) Rs2Bank.closeBank(); return; }
        if (!v.geOpen) { if (authorized()) Rs2GrandExchange.openExchange(); return; }
        if (v.detail) {
            if (authorized()) Rs2GrandExchange.backToOverview();
            return;
        }
        BankSellerClient.View live = client.read(false);
        if (!safe(live) || !live.overview()) return;

        List<SaleJournal.Entry> before = List.copyOf(records.values());
        boolean allowExternal = config.collectUnmanagedOffers();
        Set<Integer> external = allowExternal ? SaleCollection.externalTerminalSlots(live,before) : Set.of();
        List<SaleJournal.Entry> collecting = SaleCollection.prepare(live, before, allowExternal);
        if (collecting.size() != before.size() || !SaleCollection.canDispatch(live,collecting,allowExternal)) {
            status("Waiting for verified GE collection state"); return;
        }
        replaceRecords(collecting);
        entry = first(SaleJournal.Phase.COLLECT);
        status("Collecting available offers to bank");
        BankSellerClient.CollectDispatch result = client.collectToBank(collecting, allowExternal,
                () -> authorized() && (!allowExternal || config.collectUnmanagedOffers()));
        if (result == BankSellerClient.CollectDispatch.REFUSED) {
            // The client thread explicitly refused before dispatch: restore the verified live records.
            replaceRecords(before);
            entry = null;
            nextCollectRetry = System.nanoTime() + 2_000_000_000L;
            status("Collect button or offer state changed; waiting");
            return;
        }
        if (result != BankSellerClient.CollectDispatch.SENT) {
            nextCollectRetry = System.nanoTime() + 5_000_000_000L;
            status("Collect dispatch uncertain; reconciling individual records");
            return;
        }
        BankSellerClient.View receipt = await(x -> SaleCollection.complete(x, collecting, external), 10000);
        if (receipt == null) {
            nextCollectRetry = System.nanoTime() + 5_000_000_000L;
            if (authorized()) status("Rechecking collection receipts");
            return;
        }
        finishCollection(receipt, external);
    }

    private void reconcileCollect(BankSellerClient.View v) throws IOException {
        if (SaleCollection.complete(v, records.values())) { finishCollection(v, Set.of()); return; }
        // A failed/partial/restarted collection must not freeze unrelated inventory.
        // Confirm a stable snapshot before releasing uncertain ownership.
        boolean stable = true;
        for (SaleJournal.Entry e : records.values()) if (SaleCollection.pending(e)) {
            if (v.offers.size() < v.capacity || !v.inventoryReady) {
                recovery.clear(e.id); stable = false;
            } else if (!recovery.confirm(e.id, "collect:" + SaleRecovery.stableKey(v,e), System.nanoTime())) stable = false;
        }
        if (!stable) { status("Rechecking collection receipts"); return; }

        Map<Integer, SaleJournal.Entry> next = new TreeMap<>(records);
        long sold = 0, gp = 0;
        Set<Integer> skip = new HashSet<>();
        for (SaleJournal.Entry e : records.values()) if (SaleCollection.pending(e)) {
            SaleRecovery.CollectionDecision decision = SaleRecovery.collection(v,e);
            if (decision == SaleRecovery.CollectionDecision.CREDIT) {
                next.remove(e.id); sold += e.sold; gp += e.spent;
                if (e.sold < e.quantity) skip.add(e.id);
            } else if (decision == SaleRecovery.CollectionDecision.RESUME) {
                // Still exists: return it to LIVE and retry collection after a cooldown.
                next.put(e.id,e.resumeLive());
            } else {
                next.remove(e.id); skip.add(e.id);
                LOG.warn("KSP Bank Seller: retired ambiguous collection record {} ({})", e.name,
                        SaleRecovery.fingerprint(v,e));
            }
            recovery.clear(e.id);
        }
        replaceRecords(next.values());
        units += sold; proceeds += gp; cancelled.addAll(skip);
        entry = null; nextScan = 0;
        nextCollectRetry = System.nanoTime() + 3_000_000_000L;
        status("Collection reconciled; continuing inventory queue");
    }

    private void finishCollection(BankSellerClient.View receipt, Set<Integer> external) throws IOException {
        if (!SaleCollection.complete(receipt, records.values(), external)) throw new IllegalStateException("Unproven collection");
        Map<Integer, SaleJournal.Entry> next = new TreeMap<>(records);
        long sold = 0, gp = 0;
        Set<Integer> cancelledNow = new HashSet<>();
        int count = 0;
        for (SaleJournal.Entry e : records.values()) {
            if (e.phase == SaleJournal.Phase.COLLECT) {
                next.remove(e.id); sold += e.sold; gp += e.spent; count++;
                if (e.sold < e.quantity) cancelledNow.add(e.id);
            } else if (e.phase == SaleJournal.Phase.COLLECT_WATCH) next.put(e.id, e.resumeLive());
            recovery.clear(e.id);
        }
        replaceRecords(next.values());
        units += sold; proceeds += gp; cancelled.addAll(cancelledNow);
        entry = null;
        status("Collected " + (count + external.size()) + " completed offer(s) to bank");
        nextScan = 0;
    }

    private void retire(SaleJournal.Entry e, BankSellerClient.View view, String reason) throws IOException {
        Map<Integer, SaleJournal.Entry> next = new TreeMap<>(records);
        next.remove(e.id);
        replaceRecords(next.values());
        cancelled.add(e.id); recovery.clear(e.id);
        LOG.warn("KSP Bank Seller: {}: {} ({})", reason, e.name, SaleRecovery.fingerprint(view,e));
        entry = null; nextScan = 0;
        status("Skipped " + e.name + "; continuing");
    }

    private void replaceRecords(java.util.Collection<SaleJournal.Entry> entries) throws IOException {
        Map<Integer, SaleJournal.Entry> next = new TreeMap<>();
        for (SaleJournal.Entry e : entries) {
            if (next.put(e.id, e) != null) throw new IllegalStateException("Duplicate queued item");
        }
        journal.saveAll(next.values());
        records.clear();
        records.putAll(next);
    }

    private boolean safe(BankSellerClient.View v) { return authorized() && v != null && v.usable && v.nearGe && !v.pin && v.inventoryReady; }
    private BankSellerClient.View await(Predicate<BankSellerClient.View> exact, long millis) throws InterruptedException {
        long deadline = System.nanoTime() + millis * 1_000_000L;
        while (authorized() && System.nanoTime() < deadline) {
            BankSellerClient.View v = client.read(false);
            if (!safe(v)) return null;
            if (exact.test(v)) return v;
            Thread.sleep(150);
        }
        return null;
    }
    private long liveQuote(int id) { long time = now(); return quote(feed.current(time), id, time); }
    private long quote(CopilotPriceFeed.View data, int id, long time) {
        if (priceSource().usesCopilot() && data!=null) {
            CopilotMarketProtocol.Price observed=data.snapshot.prices.get(id);
            if (PriceQuote.from(observed,time,config.maxPriceAgeMinutes(),config.quickSell())!=null)
                return SalePolicy.price(data.snapshot,id,time,config.maxPriceAgeMinutes(),config.quickSell(),config.minUnitPrice());
        }
        if (!priceSource().usesWiki() && !priceSource().usesReference()) return 0;
        KspGePrices.Quote fallback=priceSource().usesReference()
            ? KspGePrices.referenceQuote(id,60L*config.maxPriceAgeMinutes(),priceSource())
            : KspGePrices.wikiQuote(id,60L*config.maxPriceAgeMinutes());
        if (fallback==null) return 0;
        long price=config.quickSell()?fallback.sell:fallback.buy;
        return price>=config.minUnitPrice()?price:0;
    }
    private static long now() { return Instant.now().getEpochSecond(); }
    private void save(SaleJournal.Entry next) throws IOException {
        Map<Integer, SaleJournal.Entry> batch = new TreeMap<>(records);
        batch.put(next.id, next);
        replaceRecords(batch.values()); entry = next;
    }
    private void block(String reason) { blocked = true; status(reason); LOG.warn("KSP Bank Seller: {}", reason); }
    private void status(String reason) {
        SaleJournal.Entry e = entry;
        display = new Display(reason, e == null ? "" : e.name, e == null ? 0 : e.quantity,
                e == null ? 0 : e.price, units, proceeds,
                (int) records.values().stream().filter(x -> SaleBatch.inventoryQueued(x)).count(),
                (int) records.values().stream().filter(x -> x.phase == SaleJournal.Phase.LIVE || SaleCollection.pending(x)).count());
    }
    @Override public void close() { running = false; feed.close(); }
    void releaseJournal() {
        try { journal.release(); } catch (IOException failure) { LOG.warn("Cannot release Bank Seller journal", failure); }
    }
}
