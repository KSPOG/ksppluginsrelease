package net.runelite.client.plugins.microbot.kspbankseller;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.Set;
import java.util.function.Predicate;
import net.runelite.api.widgets.Widget;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.grandexchange.Rs2GrandExchange;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.inventory.Rs2ItemModel;
import net.runelite.client.plugins.microbot.util.keyboard.Rs2Keyboard;
import net.runelite.client.plugins.microbot.util.widget.Rs2Widget;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Multiple owned offers; one verified irreversible action at a time. Never touches foreign offers. */
final class BankSellerEngine implements AutoCloseable {
    private static final Logger LOG = LoggerFactory.getLogger(BankSellerEngine.class);
    private final BankSellerConfig config;
    private final BankSellerClient client;
    private final SaleJournal journal;
    private final CopilotPriceFeed feed = new CopilotPriceFeed();
    private final Set<Integer> cancelled = new HashSet<>();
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

    private boolean authorized() { return running && !Thread.currentThread().isInterrupted()
            && config.publicFeedEnabled() && config.executeSales(); }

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
            feed.tick(authorized() && !blocked && v != null && v.usable && v.nearGe);
            if (blocked) return;
            if (!authorized()) { status("Enable public data and automatic selling"); return; }
            if (v == null || !v.usable) { status("Waiting for a safe, supported world"); return; }
            if (!v.nearGe) { status("Start at the Grand Exchange bank"); return; }
            if (v.pin) { status("Unlock bank manually"); return; }
            if (records.values().stream().anyMatch(e -> !v.same(e))) { status("Return to the recorded account and world"); return; }
            if (!v.inventoryReady) { status("Waiting for inventory"); return; }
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
                SaleJournal.Phase.WITHDRAW, SaleJournal.Phase.SUBMIT, SaleJournal.Phase.COLLECT}) {
            entry = first(phase);
            if (entry == null) continue;
            switch (phase) {
                case WITHDRAW: reconcileWithdraw(v); break;
                case SUBMIT: reconcileSubmit(v); break;
                case COLLECT: reconcileCollect(v); break;
                default: throw new IllegalStateException("Unexpected recovery phase");
            }
            return;
        }

        SaleJournal.Entry terminal = null;
        for (SaleJournal.Entry e : records.values()) {
            if (e.phase == SaleJournal.Phase.HELD || e.phase == SaleJournal.Phase.QUEUED) {
                if (!v.held(e) || v.occupied.contains(e.id) || v.occupied.contains(e.rawId)) {
                    entry = e; block("Queued inventory or item ownership changed"); return;
                }
            } else if (e.phase == SaleJournal.Phase.LIVE) {
                SalePolicy.Offer offer = v.offer(e.slot);
                if (offer == null || !offer.owns(e) || !v.absent(e)) {
                    entry = e; block("Owned offer changed; no collection attempted"); return;
                }
                if (offer.terminal() && terminal == null) terminal = e;
            }
        }

        // Fill a whole inventory trip, regardless of how many GE slots are free.
        entry = first(SaleJournal.Phase.HELD);
        if (entry != null) {
            if (v.bankOpen && freshBank(v) && SaleBatch.canQueue(v, records.values()) && !v.prompt
                    && feed.current(now()) != null) scan(v);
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
                    block("Unexpected GE draft; no queued item submitted"); return;
                }
                entry = draft;
                sell(v);
                return;
            }
            int slot = availableSlot(v);
            if (slot < 0) {
                if (terminal != null) { entry = terminal; observe(v); return; }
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
                if (terminal != null) { entry = terminal; observe(v); return; }
                status("Queued inventory waiting for fresh sell prices"); return;
            }
            entry = candidate;
            sell(v);
            return;
        }

        if (terminal != null) { entry = terminal; observe(v); return; }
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
        if (data == null) { status(feed.status(now)); return; }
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
            block("Withdrawal guard changed; no withdrawal dispatched"); return;
        }
        if (!authorized()) return;
        // Verify the exact cached bank row before using the SDK's Withdraw-All action.
        // Do not call Withdraw-All on a linked-ID/name fallback or use Withdraw-X.
        Rs2ItemModel row = Rs2Bank.get(item -> item.getId() == pending.id && item.getQuantity() == pending.quantity);
        if (row == null || !Rs2Bank.hasWithdrawAsNote() || !authorized()) {
            block("Exact bank stack or note mode changed; no withdrawal dispatched"); return;
        }
        Rs2Bank.withdrawAll(pending.id);
        BankSellerClient.View receipt = await(x -> x.same(pending) && x.bankOpen && x.held(pending)
                && x.bankCount(pending.id) == 0 && x.bankEpoch > live.bankEpoch, 8000);
        if (receipt == null) { if (authorized()) block("Withdrawal not proven; inspect inventory and bank"); return; }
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
        block("Pending withdrawal not proven; inspect the recovery record");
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
        if (!safe(confirmed) || !confirmed.draft(e) || confirmed.prompt || confirmed.quantity != e.quantity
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
        if (!safe(confirmed) || !confirmed.draft(e) || confirmed.prompt || confirmed.quantity != e.quantity
                || confirmed.price != e.price || liveQuote(e.id) != e.price
                || !client.stillEligible(e, SalePolicy.exclusions(config.excludeItems()))) {
            block("Confirmation guard failed; no repeat"); return;
        }
        confirmation = client.button(e, BankSellerClient.CONFIRM_CHILD);
        if (confirmation == null || !authorized()) { block("Confirmation unavailable; inspect draft"); return; }
        Rs2Widget.clickWidget(confirmation);
        BankSellerClient.View receipt = await(x -> x.same(e) && x.absent(e)
                && x.offer(e.slot) != null && x.offer(e.slot).owns(e), 10000);
        if (receipt == null) { if (authorized()) block("Offer not proven; check GE for price warning or pending sale"); return; }
        save(e.phase(SaleJournal.Phase.LIVE));
    }

    private boolean setField(SaleJournal.Entry e, int child, String prompt, long value, boolean quantity)
            throws InterruptedException {
        BankSellerClient.View v = client.read(false);
        if (!safe(v) || !v.draft(e) || v.prompt) return false;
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

    private void reconcileSubmit(BankSellerClient.View v) throws IOException {
        if (v.absent(entry) && v.offer(entry.slot) != null && v.offer(entry.slot).owns(entry)) {
            save(entry.phase(SaleJournal.Phase.LIVE)); return;
        }
        block("Pending offer not proven; inspect GE and inventory before recovery");
    }

    private void observe(BankSellerClient.View v) throws IOException, InterruptedException {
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
        List<SaleJournal.Entry> collecting = SaleCollection.prepare(live, before);
        if (collecting.isEmpty()) {
            status("Collect blocked: clear unrelated GE offers or verify slots");
            return;
        }
        replaceRecords(collecting);
        entry = first(SaleJournal.Phase.COLLECT);
        status("Collecting completed offers using GE Collect button");
        BankSellerClient.CollectDispatch result = client.collectToBank(collecting, this::authorized);
        if (result == BankSellerClient.CollectDispatch.REFUSED) {
            // The client thread explicitly refused before dispatch: restore the verified live records.
            replaceRecords(before);
            entry = null;
            status("Collect button or offer state changed; waiting");
            return;
        }
        if (result != BankSellerClient.CollectDispatch.SENT) {
            block("Collect dispatch uncertain; inspect GE overview");
            return;
        }
        BankSellerClient.View receipt = await(x -> SaleCollection.complete(x, collecting), 10000);
        if (receipt == null) {
            if (authorized()) block("Collect-all receipt not proven; inspect GE overview");
            return;
        }
        finishCollection(receipt);
    }

    private void reconcileCollect(BankSellerClient.View v) throws IOException {
        if (SaleCollection.complete(v, records.values())) { finishCollection(v); return; }
        block("Pending overview collection not proven; inspect GE slots (no automatic retry)");
    }

    private void finishCollection(BankSellerClient.View receipt) throws IOException {
        if (!SaleCollection.complete(receipt, records.values())) throw new IllegalStateException("Unproven collection");
        Map<Integer, SaleJournal.Entry> next = new TreeMap<>(records);
        long sold = 0, gp = 0;
        Set<Integer> cancelledNow = new HashSet<>();
        int count = 0;
        for (SaleJournal.Entry e : records.values()) {
            if (e.phase == SaleJournal.Phase.COLLECT) {
                next.remove(e.id);
                sold += e.sold;
                gp += e.spent;
                count++;
                if (e.sold < e.quantity) cancelledNow.add(e.id);
            } else if (e.phase == SaleJournal.Phase.COLLECT_WATCH) {
                // In-progress offers remain owned, even when some proceeds were collected.
                next.put(e.id, e.resumeLive());
            }
        }
        replaceRecords(next.values());
        units += sold;
        proceeds += gp;
        cancelled.addAll(cancelledNow);
        entry = null;
        status("Collected " + count + " completed offer(s) to bank");
        nextScan = 0;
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
        return data == null ? 0 : SalePolicy.price(data.snapshot, id, time, config.maxPriceAgeMinutes(), config.quickSell(), config.minUnitPrice());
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
