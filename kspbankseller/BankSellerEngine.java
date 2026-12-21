package net.runelite.client.plugins.microbot.kspbankseller;

import java.io.IOException;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Predicate;
import net.runelite.api.widgets.Widget;
import net.runelite.client.plugins.microbot.util.bank.Rs2Bank;
import net.runelite.client.plugins.microbot.util.grandexchange.GrandExchangeSlots;
import net.runelite.client.plugins.microbot.util.grandexchange.Rs2GrandExchange;
import net.runelite.client.plugins.microbot.util.inventory.Rs2Inventory;
import net.runelite.client.plugins.microbot.util.keyboard.Rs2Keyboard;
import net.runelite.client.plugins.microbot.util.widget.Rs2Widget;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** One owned transaction at a time. Never collects, cancels or reprices another offer. */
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
    private SaleJournal.Entry entry;
    private long nextScan;
    private long units, proceeds;
    private volatile Display display = new Display("Initialising", "", 0, 0, 0, 0);

    static final class Display {
        final String status, item;
        final int quantity;
        final long price, sold, gp;
        Display(String status, String item, int quantity, long price, long sold, long gp) {
            this.status = status; this.item = item; this.quantity = quantity;
            this.price = price; this.sold = sold; this.gp = gp;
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
                entry = journal.load(); loaded = true;
            }
            BankSellerClient.View v = client.read(false);
            feed.tick(authorized() && !blocked && v != null && v.usable && v.nearGe);
            if (blocked) return;
            if (!authorized()) { status("Enable public data and automatic selling"); return; }
            if (v == null || !v.usable) { status("Waiting for a safe, supported world"); return; }
            if (!v.nearGe) { status("Start at the Grand Exchange bank"); return; }
            if (v.pin) { status("Unlock bank manually"); return; }
            if (entry != null && !v.same(entry)) { status("Return to the recorded account and world"); return; }
            if (!v.inventoryReady) { status("Waiting for inventory"); return; }
            if (!v.bankOpen) closedBankEpoch = v.bankEpoch;
            if (!v.sameAccount(bankAccount, bankWorld)) {
                bankAccount = v.account; bankWorld = v.world; closedBankEpoch = v.bankEpoch;
                // The first bank opening must be new for this session, not a stale cached container.
                if (v.bankOpen && entry == null && !v.prompt) { Rs2Bank.closeBank(); return; }
            }
            if (entry != null) {
                switch (entry.phase) {
                    case WITHDRAW: reconcileWithdraw(v); break;
                    case HELD: sell(v); break;
                    case SUBMIT: reconcileSubmit(v); break;
                    case LIVE: observe(v); break;
                    case COLLECT: reconcileCollect(v); break;
                    default: throw new IllegalStateException("Unknown phase");
                }
            } else {
                if (System.nanoTime() >= nextScan) scan(v);
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        } catch (Exception failure) {
            if (running) {
                LOG.warn("Bank seller stopped safely", failure);
                block("Manual review: " + failure.getClass().getSimpleName());
            }
        }
    }

    private void scan(BankSellerClient.View v) throws IOException, InterruptedException {
        long now = now();
        CopilotPriceFeed.View data = feed.current(now);
        if (data == null) { status(feed.status(now)); return; }
        if (v.firstFree() < 0) { status("Waiting for a free GE slot"); return; }
        if (v.prompt || v.setup || v.detail) { status("Close unrelated GE offer or prompt"); return; }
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
        SalePolicy.Plan best = null;
        for (SalePolicy.Stock s : bank.stock) {
            if (cancelled.contains(s.id)) continue;
            long price = quote(data, s.id, now);
            SalePolicy.Plan p = SalePolicy.plan(s, bank.members, exclusions, bank.occupied, bank.inventory,
                    bank.free, config.keepEach(), config.maxBatch(), price);
            if (p != null && (best == null || p.value() > best.value()
                    || p.value() == best.value() && p.stock.id < best.stock.id)) best = p;
        }
        if (best == null) { status("No eligible bank stock with a fresh quote"); nextScan = System.nanoTime() + 10_000_000_000L; return; }
        SalePolicy.Plan plan = best;
        if (bank.noteMode != plan.stock.noted) {
            status(plan.stock.noted ? "Selecting withdraw as note" : "Selecting withdraw as item");
            if (!authorized()) return;
            Widget modeButton = client.withdrawModeButton(plan.stock.noted);
            if (modeButton != null) Rs2Widget.clickWidget(modeButton);
            else if (plan.stock.noted) Rs2Bank.setWithdrawAsNote(); else Rs2Bank.setWithdrawAsItem();
            BankSellerClient.View selected = await(x -> x.bankOpen && x.noteMode == plan.stock.noted
                    && x.sameAccount(bank.account, bank.world), 4000);
            if (selected == null && authorized()) block("Withdraw mode not verified; no items withdrawn");
            return;
        }
        BankSellerClient.View live = client.read(true);
        if (!safe(live) || !freshBank(live) || !live.sameAccount(bank.account, bank.world) || live.prompt
                || live.noteMode != plan.stock.noted || live.bankCount(plan.stock.id) != plan.stock.count) return;
        SalePolicy.Stock verified = live.stock.stream().filter(s -> s.id == plan.stock.id).findFirst().orElse(null);
        SalePolicy.Plan recheck = SalePolicy.plan(verified, live.members, SalePolicy.exclusions(config.excludeItems()),
                live.occupied, live.inventory, live.free, config.keepEach(), config.maxBatch(), liveQuote(plan.stock.id));
        int slot = live.firstFree();
        if (recheck == null || slot < 0 || recheck.quantity != plan.quantity || recheck.price != plan.price
                || recheck.stock.rawId != plan.stock.rawId || recheck.stock.noted != plan.stock.noted) return;
        SaleJournal.Entry pending = new SaleJournal.Entry(live.account, plan.stock.name, live.world, plan.stock.id,
                plan.stock.rawId, plan.quantity, slot, plan.stock.count, plan.price, SaleJournal.Phase.WITHDRAW, 0, 0);
        save(pending);
        status("Withdrawing bank stock");
        BankSellerClient.View beforeClick = client.read(true);
        if (!safe(beforeClick) || !freshBank(beforeClick) || !beforeClick.same(pending) || beforeClick.prompt
                || beforeClick.noteMode != plan.stock.noted || beforeClick.bankCount(pending.id) != pending.before
                || !beforeClick.absent(pending) || beforeClick.firstFree() != pending.slot
                || beforeClick.occupied.contains(pending.id) || liveQuote(pending.id) != pending.price
                || !client.stillEligible(pending, SalePolicy.exclusions(config.excludeItems()))
                || beforeClick.free < (plan.stock.noted || plan.stock.stackable ? 1 : pending.quantity)
                || (long) pending.quantity > pending.before - (long) Math.max(0, config.keepEach())
                || pending.quantity > Math.max(1, config.maxBatch())) {
            // The journal is retained on uncertainty; nothing is dispatched.
            block("Withdrawal guard changed; no withdrawal dispatched"); return;
        }
        if (!authorized()) return;
        // The exact raw bank ID is required, not the SDK's linked-item/name lookup.
        Rs2Bank.withdrawX(item -> item.getId() == pending.id && item.getQuantity() >= pending.quantity, pending.quantity);
        BankSellerClient.View receipt = await(x -> x.same(pending) && x.bankOpen && x.held(pending)
                && x.bankCount(pending.id) == pending.before - pending.quantity && x.bankEpoch > live.bankEpoch, 8000);
        if (receipt == null) { if (authorized()) block("Withdrawal not proven; inspect inventory and bank"); return; }
        save(pending.phase(SaleJournal.Phase.HELD));
    }

    private boolean freshBank(BankSellerClient.View v) {
        return v.bankOpen && closedBankEpoch >= 0 && v.bankEpoch > closedBankEpoch
                && Rs2Bank.verifyBankMirrorAfterOpen(false, closedBankEpoch);
    }

    private void reconcileWithdraw(BankSellerClient.View v) throws IOException {
        // Restart only advances on both exact receipts. A zero/partial/uncertain withdrawal is never repeated.
        if (v.bankOpen && freshBank(v) && v.held(entry) && v.bankCount(entry.id) == entry.before - entry.quantity) {
            save(entry.phase(SaleJournal.Phase.HELD)); return;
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
        if (!v.held(held)) { block("Held inventory changed; no offer submitted"); return; }
        if (!client.stillEligible(held, SalePolicy.exclusions(config.excludeItems()))) { block("Item no longer eligible or now protected"); return; }
        if (v.offer(held.slot) == null || !v.offer(held.slot).empty() || v.occupied.contains(held.id)) {
            block("Expected slot or item already occupied"); return;
        }
        long price = liveQuote(held.id);
        if (price == 0 || price * held.quantity > Integer.MAX_VALUE) { status("Waiting for a fresh valid sell price"); return; }
        if (price != held.price) { save(held.price(price)); held = entry; }
        final SaleJournal.Entry e = held;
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
        if (v.detail || v.prompt) { block("Unexpected GE screen or input; no offer submitted"); return; }
        if (!v.setup) {
            if (!v.overview() || v.firstFree() != e.slot) { block("Expected GE slot changed"); return; }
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
        SaleJournal.Entry e = entry;
        SalePolicy.Offer offer = v.offer(e.slot);
        if (offer == null || !offer.owns(e) || !v.absent(e)) { block("Owned offer changed; no collection attempted"); return; }
        if (!offer.terminal()) { status("Waiting for sale: " + offer.sold + "/" + e.quantity); return; }
        if (v.prompt || v.setup) { status("Close unrelated prompt or offer editor"); return; }
        if (v.bankOpen) { if (authorized()) Rs2Bank.closeBank(); return; }
        if (!v.geOpen) { if (authorized()) Rs2GrandExchange.openExchange(); return; }
        if (v.detail) {
            if (authorized()) Rs2GrandExchange.backToOverview();
            return;
        }
        BankSellerClient.View live = client.read(false);
        if (!safe(live) || !live.same(e) || !live.overview() || !live.absent(e)
                || live.offer(e.slot) == null || !live.offer(e.slot).owns(e) || !live.offer(e.slot).terminal()) return;
        SaleJournal.Entry collecting = e.collect(live.offer(e.slot));
        save(collecting);
        status("Collecting owned offer to bank");
        if (!authorized()) return;
        Rs2GrandExchange.collectOffer(GrandExchangeSlots.values()[e.slot], true);
        BankSellerClient.View receipt = await(x -> x.same(e) && x.absent(e)
                && x.offer(e.slot) != null && x.offer(e.slot).empty(), 10000);
        if (receipt == null) { if (authorized()) block("Collection not proven; inspect owned slot"); return; }
        finish(collecting);
    }

    private void reconcileCollect(BankSellerClient.View v) throws IOException {
        if (v.absent(entry) && v.offer(entry.slot) != null && v.offer(entry.slot).empty()) { finish(entry); return; }
        block("Pending collection not proven; inspect owned slot (no automatic retry)");
    }

    private void finish(SaleJournal.Entry e) throws IOException {
        journal.clear();
        units += e.sold;
        proceeds += e.spent;
        if (e.sold < e.quantity) cancelled.add(e.id);
        entry = null;
        status("Collected to bank");
        nextScan = System.nanoTime() + 2_000_000_000L;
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
    private void save(SaleJournal.Entry next) throws IOException { journal.save(next); entry = next; }
    private void block(String reason) { blocked = true; status(reason); LOG.warn("KSP Bank Seller: {}", reason); }
    private void status(String reason) {
        SaleJournal.Entry e = entry;
        display = new Display(reason, e == null ? "" : e.name, e == null ? 0 : e.quantity,
                e == null ? 0 : e.price, units, proceeds);
    }
    @Override public void close() { running = false; feed.close(); }
    void releaseJournal() {
        try { journal.release(); } catch (IOException failure) { LOG.warn("Cannot release Bank Seller journal", failure); }
    }
}
