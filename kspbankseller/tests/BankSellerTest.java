package net.runelite.client.plugins.microbot.kspbankseller;

import java.nio.file.Files;
import java.nio.file.Path;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import net.runelite.api.ItemComposition;
import java.util.Set;
import net.runelite.api.GrandExchangeOfferState;

public final class BankSellerTest {
    private static int assertions;
    private static void check(boolean ok, String name) {
        assertions++;
        if (!ok) throw new AssertionError(name);
    }
    private static SalePolicy.Stock stock(int id, int raw, int count, boolean trade, boolean ge,
                                           boolean normal, boolean members, boolean stack, boolean noted) {
        return new SalePolicy.Stock(id, raw, count, "Test item", trade, ge, normal, members, stack, noted);
    }
    private static SalePolicy.Plan plan(SalePolicy.Stock s, boolean members, Set<String> exclude,
                                        Set<Integer> occupied, Map<Integer,Integer> inv, int free,
                                        int keep, int max, long price) {
        return SalePolicy.plan(s, members, exclude, occupied, inv, free, keep, max, price);
    }
    private static ItemComposition definition(int id, int linked, int note, boolean stackable) {
        return (ItemComposition) Proxy.newProxyInstance(ItemComposition.class.getClassLoader(),
                new Class<?>[]{ItemComposition.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "getId": return id;
                        case "getLinkedNoteId": return linked;
                        case "getNote": return note;
                        case "getPlaceholderTemplateId": return -1;
                        case "getName": return "Test item";
                        case "isStackable": return stackable;
                        case "isTradeable": case "isGeTradeable": return true;
                        case "isMembers": return false;
                        default: throw new UnsupportedOperationException(method.getName());
                    }
                });
    }

    public static void main(String[] args) throws Exception {
        SalePolicy.Stock normal = stock(100, 101, 1000, true, true, true, false, false, true);
        check(SalePolicy.eligible(normal, false, Set.of()), "F2P GE item accepted");
        check(!SalePolicy.eligible(stock(100,101,1000,true,false,true,false,false,true), true, Set.of()), "tradeable but not GE tradeable rejected");
        check(!SalePolicy.eligible(stock(100,101,1000,false,true,true,false,false,true), true, Set.of()), "untradeable rejected");
        check(!SalePolicy.eligible(stock(100,101,1000,true,true,false,false,false,true), true, Set.of()), "note/placeholder rejected");
        check(!SalePolicy.eligible(stock(995,995,1000,true,true,true,false,true,false), true, Set.of()), "coins rejected");
        check(!SalePolicy.eligible(stock(13204,13204,1000,true,true,true,false,true,false), true, Set.of()), "platinum rejected");
        SalePolicy.Stock members = stock(100,101,1000,true,true,true,true,false,true);
        check(!SalePolicy.eligible(members, false, Set.of()), "members item rejected on F2P");
        check(SalePolicy.eligible(members, true, Set.of()), "members item accepted on P2P");
        for (String token : new String[]{"100", "101", "  TEST ITEM  "})
            check(!SalePolicy.eligible(normal, true, SalePolicy.exclusions(token)), "protected ID/name " + token);
        check(!SalePolicy.eligible(stock(100,101,0,true,true,true,false,false,true), true, Set.of()), "zero quantity rejected");
        check(plan(normal,false,Set.of(),Set.of(),Map.of(),1,50,2000,100) == null, "whole stack protected by reserve");
        check(plan(normal,false,Set.of(),Set.of(),Map.of(),1,0,2000,100).quantity == 1000, "withdraw entire noted stack");
        check(plan(normal,false,Set.of(),Set.of(),Map.of(),1,0,133,100) == null, "skip stack above batch safety limit");
        check(plan(normal,false,Set.of(),Set.of(),Map.of(),1,1000,2000,100) == null, "whole stock protected");
        check(plan(normal,false,Set.of(),Set.of(100),Map.of(),1,0,1000,100) == null, "existing GE offer");
        check(plan(normal,false,Set.of(),Set.of(),Map.of(100,1),1,0,1000,100) == null, "existing unnoted inventory");
        check(plan(normal,false,Set.of(),Set.of(),Map.of(101,1),1,0,1000,100) == null, "existing noted inventory");
        check(plan(normal,false,Set.of(),Set.of(),Map.of(),0,0,1000,100) == null, "full inventory");
        check(plan(normal,false,Set.of(),Set.of(),Map.of(),1,0,1000,0) == null, "zero quote");
        check(plan(normal,false,Set.of(),Set.of(),Map.of(),1,0,1000,Integer.MAX_VALUE) == null, "skip stack above offer GP cap");
        check(plan(stock(100,101,1,true,true,true,false,false,true),false,Set.of(),Set.of(),Map.of(),1,0,1000,Integer.MAX_VALUE).quantity == 1, "one full stack at exact cap");
        check(plan(stock(100,101,100000,true,true,true,false,false,true),false,Set.of(),Set.of(),Map.of(),1,0,Integer.MAX_VALUE,100).quantity == 100000, "large complete stack, no artificial 10000 cap");
        check(plan(normal,false,Set.of(),Set.of(),Map.of(),1,0,1000,(long)Integer.MAX_VALUE+1) == null, "unsupported long price");
        check(plan(stock(100,100,1000,true,true,true,false,false,false),false,Set.of(),Set.of(),Map.of(),5,0,1000,100) == null, "unnotable nonstackable skipped");
        check(plan(stock(100,100,1000,true,true,true,false,true,false),false,Set.of(),Set.of(),Map.of(),1,0,1000,100).quantity == 1000, "stackable capacity");

        check(!SalePolicy.eligible(stock(100,100,1,true,true,true,false,true,true), true, Set.of()), "invalid identical noted ID rejected");
        check(!SalePolicy.eligible(stock(100,101,1,true,true,true,false,true,false), true, Set.of()), "unverified alternate ID rejected");
        ItemComposition base = definition(100, 101, -1, false);
        ItemComposition note = definition(101, 100, 799, true);
        SalePolicy.Stock resolved = BankSellerClient.resolveStock(100, 1200, Map.of(100,base,101,note)::get);
        check(resolved != null && resolved.noted && resolved.rawId == 101, "reciprocal note selected");
        ItemComposition stackWithNote = definition(100, 101, -1, true);
        resolved = BankSellerClient.resolveStock(100, 1200, Map.of(100,stackWithNote,101,note)::get);
        check(resolved != null && resolved.noted && resolved.rawId == 101, "stackable with valid note still selects note");
        check(BankSellerClient.resolveStock(100, 1200, Map.of(100,base,101,definition(101,102,799,true))::get) == null, "broken reciprocal link skipped");
        check(BankSellerClient.resolveStock(100, 1200, Map.of(100,stackWithNote)::get) == null, "missing linked note skipped instead of raw fallback");
        resolved = BankSellerClient.resolveStock(100, 1200, Map.of(100,definition(100,-1,-1,true))::get);
        check(resolved != null && !resolved.noted && resolved.rawId == 100 && SalePolicy.eligible(resolved,true,Set.of()), "naturally stackable unnotable goods supported");
        resolved = BankSellerClient.resolveStock(100, 1200, Map.of(100,definition(100,-1,-1,false))::get);
        check(!SalePolicy.eligible(resolved,true,Set.of()), "unnotable nonstack cannot be liquidated");

        long now = 100000;
        CopilotMarketProtocol.Snapshot snapshot = new CopilotMarketProtocol.Snapshot(
                Map.of(100,new CopilotMarketProtocol.Price(100,200,now-30,now-60),
                       200,new CopilotMarketProtocol.Price(100,200,now-1900,now-60),
                       300,new CopilotMarketProtocol.Price(200,100,now-30,now-60),
                       400,new CopilotMarketProtocol.Price(100,200,now+1,now-60)), now);
        check(SalePolicy.price(snapshot,100,now,30,true,1) == 100, "quick uses low");
        check(SalePolicy.price(snapshot,100,now,30,false,1) == 200, "passive uses high");
        check(SalePolicy.price(snapshot,100,now,30,true,101) == 0, "minimum unit price");
        check(SalePolicy.price(snapshot,999,now,30,true,1) == 0, "missing exact ID");
        check(SalePolicy.price(snapshot,200,now,30,true,1) == 0, "stale side rejected");
        check(SalePolicy.price(snapshot,300,now,30,true,1) == 0, "inverted quote rejected");
        check(SalePolicy.price(snapshot,400,now,30,true,1) == 0, "future timestamp rejected");
        check(SalePolicy.price(snapshot,100,now+181,30,true,1) == 0, "stale snapshot rejected");

        Path dir = Files.createTempDirectory("bank-seller-test");
        Path file = dir.resolve("pending.properties");
        SaleJournal journal = new SaleJournal(file);
        SaleJournal other = new SaleJournal(file);
        try {
            check(journal.acquire(), "journal lock");
            check(!other.acquire(), "second instance excluded");
            check(journal.loadAll().isEmpty(), "empty journal");
            SaleJournal.Entry e = new SaleJournal.Entry("Example", "Test item", 301,100,101,10,-1,100,100,SaleJournal.Phase.WITHDRAW,0,0);
            journal.saveAll(List.of(e));
            check(journal.loadAll().get(0).phase == SaleJournal.Phase.WITHDRAW && journal.loadAll().get(0).quantity == 10, "withdraw intent survives restart");
            journal.saveAll(List.of(e.phase(SaleJournal.Phase.HELD)));
            check(journal.loadAll().get(0).phase == SaleJournal.Phase.HELD, "held recovery");
            e = e.phase(SaleJournal.Phase.QUEUED).slot(1);
            journal.saveAll(List.of(e.phase(SaleJournal.Phase.SUBMIT)));
            check(journal.loadAll().get(0).phase == SaleJournal.Phase.SUBMIT, "submit intent survives restart");
            SalePolicy.Offer offer = new SalePolicy.Offer(100,10,4,100,400,GrandExchangeOfferState.SELLING);
            check(offer.owns(e) && !offer.terminal(), "owned live offer");
            check(!new SalePolicy.Offer(100,11,0,100,0,GrandExchangeOfferState.SELLING).owns(e), "wrong quantity");
            check(!new SalePolicy.Offer(100,10,0,101,0,GrandExchangeOfferState.SELLING).owns(e), "wrong price");
            check(!new SalePolicy.Offer(101,10,0,100,0,GrandExchangeOfferState.SELLING).owns(e), "wrong item");
            check(!new SalePolicy.Offer(100,10,0,100,0,GrandExchangeOfferState.BUYING).owns(e), "buy offer not owned");
            SalePolicy.Offer sold = new SalePolicy.Offer(100,10,10,100,990,GrandExchangeOfferState.SOLD);
            check(sold.owns(e) && sold.terminal(), "terminal owned sale");
            SalePolicy.Offer cancelled = new SalePolicy.Offer(100,10,4,100,396,GrandExchangeOfferState.CANCELLED_SELL);
            check(cancelled.owns(e) && cancelled.terminal(), "partial cancellation");
            journal.saveAll(List.of(e.collect(cancelled)));
            check(journal.loadAll().get(0).phase == SaleJournal.Phase.COLLECT && journal.loadAll().get(0).sold == 4 && journal.loadAll().get(0).spent == 396, "actual collection receipt persisted");
            BankSellerClient.View view = new BankSellerClient.View();
            view.account = "Example"; view.world = 301; view.slot = 2; view.sell = true; view.setup = true;
            view.selectedId = 100; view.inventoryReady = true; view.inventory.put(101,10);
            view.offers.add(null); view.offers.add(new SalePolicy.Offer(0,0,0,0,0,GrandExchangeOfferState.EMPTY));
            check(view.draft(e), "exact draft");
            view.selectedId = 101; check(view.draft(e), "linked noted ID");
            view.selectedId = 999; check(!view.draft(e), "wrong selected item");
            view.selectedId = 100; view.slot = 3; check(!view.draft(e), "wrong slot");
            view.slot = 2; view.sell = false; check(!view.draft(e), "wrong direction");
            view.sell = true; view.inventory.put(101,9); check(!view.draft(e), "incorrect held quantity");
            view.inventory.put(101,10); view.world = 302; check(!view.draft(e), "world changed");
            view.world = 301; view.account = "Other"; check(!view.draft(e), "account changed");
            view.account = "Example"; view.inventory.put(100,1); check(!view.draft(e), "conflicting unnoted inventory");
            view.inventory.clear(); check(view.absent(e), "both raw IDs absent");
            // The previous log showed a fully held noted item abandoned after interrupted submit.
            BankSellerClient.View retry = new BankSellerClient.View();
            retry.account = e.account; retry.world = e.world; retry.capacity = 3;
            retry.geOpen = retry.usable = retry.nearGe = retry.inventoryReady = true;
            retry.inventory.put(e.rawId,e.quantity);
            SalePolicy.Offer retryEmpty = new SalePolicy.Offer(0,0,0,0,0,GrandExchangeOfferState.EMPTY);
            for (int i=0;i<3;i++) retry.offers.add(retryEmpty);
            SaleJournal.Entry submitting = e.phase(SaleJournal.Phase.SUBMIT);
            check(SaleRecovery.canRequeueSubmit(retry,submitting), "fully held exact stack and empty offer requeues");
            retry.inventory.put(e.rawId,e.quantity-1);
            check(!SaleRecovery.canRequeueSubmit(retry,submitting), "partial stack cannot requeue");
            retry.inventory.put(e.rawId,e.quantity);
            retry.offers.set(0,new SalePolicy.Offer(e.id,e.quantity,0,e.price,0,GrandExchangeOfferState.SELLING));
            check(!SaleRecovery.canRequeueSubmit(retry,submitting), "matching item in any slot prevents duplicate");
            retry.offers.set(0,retryEmpty); retry.offers.set(e.slot,null);
            check(!SaleRecovery.canRequeueSubmit(retry,submitting), "unknown original offer slot rejected");
            retry.offers.set(e.slot,retryEmpty); retry.offers.set(2,null);
            check(!SaleRecovery.canRequeueSubmit(retry,submitting), "unknown other offer slot rejected");
            retry.offers.set(2,retryEmpty); retry.gePopup = true;
            check(!SaleRecovery.canRequeueSubmit(retry,submitting), "open GE warning is not an interrupted submission receipt");
            retry.gePopup = false; retry.setup = true;
            check(!SaleRecovery.canRequeueSubmit(retry,submitting), "draft must be closed before requeue");
            retry.setup = false;
            check(!SaleRecovery.canRequeueSubmit(retry,e), "only durable SUBMIT intent can requeue");
            retry.account = "Other";
            check(!SaleRecovery.canRequeueSubmit(retry,submitting), "wrong account cannot requeue");
            retry.account = e.account; retry.inventory.clear();
            check(!SaleRecovery.canRequeueSubmit(retry,submitting), "missing inventory cannot requeue");
                        // Simulate full inventory trips independently of the GE capacity.
            SaleJournal.Entry one = new SaleJournal.Entry("Example","One",301,200,201,500,-1,600,10,SaleJournal.Phase.QUEUED,0,0);
            SaleJournal.Entry two = new SaleJournal.Entry("Example","Two",301,300,301,1000,-1,1000,50,SaleJournal.Phase.QUEUED,0,0);
            SaleJournal.Entry oneLive = one.slot(0).phase(SaleJournal.Phase.LIVE);
            SaleJournal.Entry twoLive = two.slot(2).phase(SaleJournal.Phase.LIVE);
            view.capacity = 3; view.free = 27; view.offers.clear(); view.occupied.clear();
            SalePolicy.Offer empty = new SalePolicy.Offer(0,0,0,0,0,GrandExchangeOfferState.EMPTY);
            view.offers.add(empty);
            view.offers.add(new SalePolicy.Offer(999,1,0,100,0,GrandExchangeOfferState.BUYING));
            view.offers.add(empty); view.occupied.add(999);
            check(SaleBatch.nextSlot(view,List.of(),8) == 0, "first available F2P slot");
            check(SaleBatch.nextSlot(view,List.of(one,two),8) == 0, "withdrawn stacks do not reserve any free slot");
            check(SaleBatch.nextSlot(view,List.of(oneLive,two),8) == 2, "assign second item past foreign slot");
            check(SaleBatch.nextSlot(view,List.of(oneLive,twoLive),8) == -1, "all available F2P slots occupied");
            check(SaleBatch.nextSlot(view,List.of(oneLive),1) == -1, "user configured concurrency cap");
            check(SaleBatch.conflicts(List.of(one),stock(200,201,10,true,true,true,false,false,true)), "same stock cannot queue twice");
            check(SaleBatch.occupied(view,List.of(one)).containsAll(Set.of(999,200,201)), "foreign and queued identities protected");
            view.free = 0;
            check(!SaleBatch.canQueue(view,List.of()), "no additional stack when inventory full");
            check(SaleBatch.nextSlot(view,List.of(one,two),8) == 0, "full inventory can still sell");
            java.util.ArrayList<SaleJournal.Entry> filling = new java.util.ArrayList<>();
            for (int n=0;n<28;n++) {
                view.free = 28-n;
                check(SaleBatch.canQueue(view,filling), "F2P inventory space " + n + " independent of three GE slots");
                filling.add(new SaleJournal.Entry("Example","Stock "+n,301,1000+n*2,1001+n*2,100,-1,100,10,SaleJournal.Phase.HELD,0,0));
            }
            view.free=0;
            check(!SaleBatch.canQueue(view,filling), "stop after 28 stacks");
            journal.saveAll(filling);
            check(journal.loadAll().size() == 28 && journal.loadAll().stream().allMatch(q -> q.slot == -1), "28 recoverable unassigned bank stacks");
            java.util.ArrayList<SaleJournal.Entry> drain = new java.util.ArrayList<>();
            for (SaleJournal.Entry q : filling) drain.add(q.phase(SaleJournal.Phase.QUEUED));
            journal.saveAll(drain);
            check(!SaleBatch.canQueue(view,drain), "drain mode refuses banking");
            view.free = 10;
            check(!SaleBatch.canQueue(view,drain), "do not refill freed inventory spaces during drain");
            check(journal.loadAll().stream().allMatch(q -> q.phase == SaleJournal.Phase.QUEUED), "restart preserves drain phase");
            check(SaleBatch.nextSlot(view,drain,8) == 0, "28 stacks can be listed starting from first free F2P slot");
            view.offers.set(0,new SalePolicy.Offer(200,500,0,10,0,GrandExchangeOfferState.SELLING));
            view.offers.set(2,new SalePolicy.Offer(300,1000,0,50,0,GrandExchangeOfferState.SELLING));
            check(SaleBatch.nextSlot(view,List.of(oneLive,twoLive),8) == -1, "no actual GE slots free");
            check(SaleBatch.canQueue(view,List.of(oneLive,twoLive)), "empty managed inventory refills even while all slots are occupied");
            view.free=28; view.capacity=8; view.offers.clear();
            for (int n=0;n<8;n++) view.offers.add(empty);
            java.util.ArrayList<SaleJournal.Entry> eight = new java.util.ArrayList<>();
            for (int n=0;n<8;n++) {
                check(SaleBatch.nextSlot(view,eight,8) == n, "members listing slot " + n);
                eight.add(new SaleJournal.Entry("Example","Active "+n,301,2000+n*2,2001+n*2,100,n,100,10,SaleJournal.Phase.LIVE,0,0));
            }
            check(SaleBatch.nextSlot(view,eight,8) == -1, "eight members slots occupied");
            check(SaleBatch.canQueue(view,eight), "all eight offers active does not prevent new inventory trip");
            java.util.ArrayList<SaleJournal.Entry> max = new java.util.ArrayList<>(eight); max.addAll(filling);
            journal.saveAll(max);
            check(journal.loadAll().size() == 36, "8 active offers plus 28 inventory stacks recover");
            check(!SaleBatch.canQueue(view,max), "36-record bound");
            journal.saveAll(List.of(one,two));
            check(journal.loadAll().size() == 2 && journal.loadAll().get(1).rawId == 301, "both independently recoverable queued stacks");
            journal.saveAll(List.of(one.slot(0).phase(SaleJournal.Phase.SUBMIT),two));
            check(journal.loadAll().get(0).phase == SaleJournal.Phase.SUBMIT && journal.loadAll().get(1).phase == SaleJournal.Phase.QUEUED, "first submission retains next queued stack");
            journal.saveAll(List.of(oneLive,two.slot(2).phase(SaleJournal.Phase.SUBMIT)));
            check(journal.loadAll().get(0).phase == SaleJournal.Phase.LIVE && journal.loadAll().get(1).phase == SaleJournal.Phase.SUBMIT, "second submission while first waits");
            journal.saveAll(List.of(oneLive,twoLive));
            check(journal.loadAll().stream().allMatch(x -> x.phase == SaleJournal.Phase.LIVE), "simultaneous live offers");
            journal.saveAll(List.of(twoLive));
            check(journal.loadAll().size() == 1 && journal.loadAll().get(0).id == two.id, "collect one without erasing others");
            check(SaleBatch.nextSlot(view,List.of(twoLive),8) == 0, "freed slot reused while other sale remains live");
            boolean conflict = false;
            try { journal.saveAll(List.of(one,one)); } catch (IllegalArgumentException expected) { conflict = true; }
            check(conflict, "duplicate item prohibited");
            conflict = false;
            try { journal.saveAll(List.of(one.slot(0).phase(SaleJournal.Phase.SUBMIT),two.phase(SaleJournal.Phase.WITHDRAW))); }
            catch (IllegalArgumentException expected) { conflict = true; }
            check(conflict, "only one irreversible unproven action");
            conflict = false;
            try { journal.saveAll(List.of(one,two.phase(SaleJournal.Phase.HELD))); }
            catch (IllegalArgumentException expected) { conflict = true; }
            check(conflict, "no mixing bank-fill and drain states");
            // Global collection: two completed sales and a partially filled active owned offer.
            SaleJournal.Entry liveOne = oneLive;
            SaleJournal.Entry liveTwo = twoLive;
            SaleJournal.Entry liveThree = new SaleJournal.Entry("Example","Three",301,400,401,100,1,100,25,SaleJournal.Phase.LIVE,0,0);
            SalePolicy.Offer soldOne = new SalePolicy.Offer(200,500,500,10,4950,GrandExchangeOfferState.SOLD);
            SalePolicy.Offer soldTwo = new SalePolicy.Offer(300,1000,250,50,12375,GrandExchangeOfferState.CANCELLED_SELL);
            SalePolicy.Offer activeThree = new SalePolicy.Offer(400,100,10,25,250,GrandExchangeOfferState.SELLING);
            BankSellerClient.View overview = new BankSellerClient.View();
            overview.account = "Example"; overview.world = 301; overview.capacity = 3;
            overview.geOpen = true; overview.inventoryReady = true; overview.free = 28;
            overview.offers.add(soldOne); overview.offers.add(activeThree); overview.offers.add(soldTwo);
            List<SaleJournal.Entry> liveBatch = List.of(liveOne,liveThree,liveTwo);
            List<SaleJournal.Entry> collectBatch = SaleCollection.prepare(overview,liveBatch);
            check(collectBatch.size() == 3 && collectBatch.get(0).phase == SaleJournal.Phase.COLLECT
                    && collectBatch.get(1).phase == SaleJournal.Phase.COLLECT_WATCH
                    && collectBatch.get(2).phase == SaleJournal.Phase.COLLECT, "one collect transaction covers all owned offers");
            check(SaleCollection.canDispatch(overview,collectBatch), "verified overview global action");
            journal.saveAll(collectBatch);
            check(journal.loadAll().size() == 3 && journal.loadAll().get(1).phase == SaleJournal.Phase.COLLECT_WATCH,
                    "atomic multi-slot collection recovery journal");
            check(!SaleCollection.complete(overview,collectBatch), "no collection receipt before click");
            overview.offers.set(0,empty);
            check(!SaleCollection.complete(overview,collectBatch), "partial terminal receipt is insufficient");
            overview.offers.set(2,empty);
            check(SaleCollection.complete(overview,collectBatch), "both terminals collected; active remains owned");
            check(collectBatch.get(1).resumeLive().phase == SaleJournal.Phase.LIVE, "active slot resumes live");
            overview.offers.set(1,empty);
            check(!SaleCollection.complete(overview,collectBatch), "unproven late completion requires review");
            overview.offers.set(1,activeThree); overview.inventory.put(401,1);
            check(!SaleCollection.complete(overview,collectBatch), "unexpected inventory collection rejected");
            overview.inventory.clear(); overview.offers.set(0,soldOne); overview.offers.set(2,soldTwo);
            overview.offers.set(1,new SalePolicy.Offer(999,1,0,100,0,GrandExchangeOfferState.BUYING));
            check(SaleCollection.prepare(overview,liveBatch).isEmpty(), "foreign offer blocks global collect");
            check(SaleCollection.prepare(overview,List.of(liveOne,liveTwo)).isEmpty(), "unmanaged slot cannot be affected even if not yet filled");
            check(!SaleCollection.canDispatch(overview,collectBatch), "foreign offer after journal write blocks click");
            overview.offers.set(1,new SalePolicy.Offer(400,100,100,25,2500,GrandExchangeOfferState.SOLD));
            check(!SaleCollection.canDispatch(overview,collectBatch), "active completion before click requires fresh plan");
            overview.offers.set(1,activeThree);
            overview.detail = true;
            check(!SaleCollection.canDispatch(overview,collectBatch), "slot detail is not overview");
            overview.detail = false;
            overview.offers.set(0,empty);
            overview.offers.set(2,empty);
            check(SaleCollection.prepare(overview,List.of(liveThree)).isEmpty(), "no completed offer avoids premature collect");
            check(SaleCollection.complete(overview,List.of(liveOne.collect(soldOne),liveThree)),
                    "v0.0.2 single-slot collection receipt still recovers");
            journal.saveAll(List.of(liveThree.watchCollection(activeThree)));
            check(journal.loadAll().get(0).phase == SaleJournal.Phase.COLLECT_WATCH, "watch-only collection journal supports external terminal slot");
            conflict = false;
            try { journal.saveAll(List.of(liveOne.collect(soldOne),liveThree.phase(SaleJournal.Phase.SUBMIT))); }
            catch (IllegalArgumentException expected) { conflict = true; }
            check(conflict, "global collection cannot overlap another irreversible action");
            // A stale journal record must recover without stopping the other slots.
            SaleRecovery recovery = new SaleRecovery();
            long start = 10_000_000_000L;
            overview.offers.set(0,empty);
            overview.offers.set(1,activeThree);
            overview.offers.set(2,soldTwo);
            check(recovery.inspect(overview,liveOne,start) == SaleRecovery.Decision.WAIT, "first empty observation is not a receipt");
            check(recovery.inspect(overview,liveOne,start+700_000_000L) == SaleRecovery.Decision.WAIT, "two snapshots insufficient");
            check(recovery.inspect(overview,liveOne,start+1_500_000_000L) == SaleRecovery.Decision.RETIRE, "stable externally cleared offer retires only that record");
            check(recovery.inspect(overview,liveThree,start+1_500_000_000L) == SaleRecovery.Decision.VALID, "healthy other offer remains owned");
            check(recovery.inspect(overview,liveTwo,start+1_500_000_000L) == SaleRecovery.Decision.VALID, "healthy completed offer remains collectable");
            overview.offers.set(0,soldOne);
            check(recovery.inspect(overview,liveOne,start+2_000_000_000L) == SaleRecovery.Decision.VALID, "transient mismatch does not retire valid returning offer");
            overview.offers.set(0,new SalePolicy.Offer(999,10,0,50,0,GrandExchangeOfferState.SELLING));
            check(recovery.inspect(overview,liveOne,start+3_000_000_000L) == SaleRecovery.Decision.WAIT, "fresh different offer mismatch checked");
            overview.offers.set(0,new SalePolicy.Offer(999,10,1,50,50,GrandExchangeOfferState.SELLING));
            check(recovery.inspect(overview,liveOne,start+3_700_000_000L) == SaleRecovery.Decision.WAIT, "foreign replacement not adopted");
            overview.offers.set(0,new SalePolicy.Offer(999,10,2,50,100,GrandExchangeOfferState.SELLING));
            check(recovery.inspect(overview,liveOne,start+4_500_000_000L) == SaleRecovery.Decision.RETIRE, "stable replacement retires stale record");
            overview.offers.set(0,null);
            check(recovery.inspect(overview,liveOne,start+5_000_000_000L) == SaleRecovery.Decision.WAIT, "missing slot not assumed empty");
            check(recovery.inspect(overview,liveOne,start+5_700_000_000L) == SaleRecovery.Decision.WAIT, "missing slot rechecked");
            check(recovery.inspect(overview,liveOne,start+6_500_000_000L) == SaleRecovery.Decision.RETIRE, "persistent null slot retires without treating as free");
            SaleJournal.Entry pendingOne = liveOne.collect(soldOne);
            check(SaleRecovery.collection(overview,pendingOne) == SaleRecovery.CollectionDecision.RETIRE, "null slot never credits a collection");
            overview.offers.set(0,empty);
            check(SaleRecovery.collection(overview,pendingOne) == SaleRecovery.CollectionDecision.CREDIT, "verified terminal receipt credits once");
            check(SaleRecovery.collection(overview,liveThree.watchCollection(activeThree).slot(0)) == SaleRecovery.CollectionDecision.RETIRE, "vanished active offer not credited");
            overview.offers.set(0,soldOne);
            check(SaleRecovery.collection(overview,pendingOne) == SaleRecovery.CollectionDecision.RESUME, "still-owned terminal retries later");
            overview.offers.set(0,new SalePolicy.Offer(999,1,1,100,100,GrandExchangeOfferState.SOLD));
            check(SaleRecovery.collection(overview,pendingOne) == SaleRecovery.CollectionDecision.RETIRE, "foreign replacement never credited");
            overview.offers.set(0,empty);
            overview.offers.set(1,new SalePolicy.Offer(999,1,1,100,100,GrandExchangeOfferState.BOUGHT));
            check(SaleCollection.externalTerminalSlots(overview,List.of(liveTwo)).equals(Set.of(1)), "external completed buy visible");
            List<SaleJournal.Entry> allowed = SaleCollection.prepare(overview,List.of(liveTwo),true);
            check(allowed.size()==1 && allowed.get(0).phase==SaleJournal.Phase.COLLECT, "global collect allowed with foreign offer enabled");
            check(!SaleCollection.canDispatch(overview,allowed,false), "strict opt-out preserves external offers");
            check(SaleCollection.canDispatch(overview,allowed,true), "global collect action allowed by setting");
            List<SaleJournal.Entry> externalOnly = SaleCollection.prepare(overview,List.of(),true);
            check(SaleCollection.canDispatch(overview,externalOnly,true), "unmanaged terminal offer can free capacity");
            overview.offers.set(2,activeThree);
            SaleJournal.Entry movedThree = liveThree.slot(2);
            List<SaleJournal.Entry> watchedOnly = SaleCollection.prepare(overview,List.of(movedThree),true);
            check(watchedOnly.size()==1 && watchedOnly.get(0).phase==SaleJournal.Phase.COLLECT_WATCH, "external-only collection watches live owned sale");
            check(SaleCollection.canDispatch(overview,watchedOnly,true), "watch-only action can dispatch");
            overview.offers.set(1,empty);
            check(SaleCollection.complete(overview,watchedOnly,Set.of(1)), "external receipt preserves owned live sale");
            // Global Collect can run safely with the rest of the inventory batch still queued.
            overview.offers.set(0,soldOne); overview.offers.set(1,activeThree); overview.offers.set(2,soldTwo);
            SaleJournal.Entry queuedFour = new SaleJournal.Entry("Example","Queued",301,500,501,600,-1,600,10,SaleJournal.Phase.QUEUED,0,0);
            overview.inventory.put(501,600); overview.free=0;
            List<SaleJournal.Entry> withQueue = SaleCollection.prepare(overview,List.of(liveOne,liveThree,liveTwo,queuedFour));
            check(withQueue.size() == 4 && withQueue.get(3).phase == SaleJournal.Phase.QUEUED, "global collect preserves unlisted inventory");
            check(SaleCollection.canDispatch(overview,withQueue), "collect directly to bank while inventory full");
            journal.saveAll(withQueue);
            check(journal.loadAll().size() == 4, "queue and global collection intent recover together");
            overview.offers.set(0,empty); overview.offers.set(2,empty);
            check(SaleCollection.complete(overview,withQueue), "freed slots proven without touching queued stack");
            overview.inventory.remove(501);
            check(!SaleCollection.complete(overview,withQueue), "unexpected queued stock loss blocks receipt");
            Files.writeString(file, "format=1\naccount=Example\nname=Legacy\nworld=301\nid=100\nrawId=101\nquantity=10\nslot=1\nbefore=100\nprice=100\nphase=HELD\nsold=0\nspent=0\n");
            check(journal.loadAll().size() == 1 && journal.loadAll().get(0).rawId == 101
                    && journal.loadAll().get(0).phase == SaleJournal.Phase.QUEUED && journal.loadAll().get(0).slot == -1, "legacy pending sale migrates to inventory queue");
            // v0.0.3 could stop after withdrawing one stack and dispatching the next.
            String legacy = "format=2\ncount=2\n";
            for (int n=0;n<2;n++) {
                String k = n+".";
                legacy += k+"account=Example\n"+k+"name=Legacy"+n+"\n"+k+"world=301\n"
                        +k+"id="+(600+n*2)+"\n"+k+"rawId="+(601+n*2)+"\n"+k+"quantity=10\n"
                        +k+"slot="+n+"\n"+k+"before=10\n"+k+"price=100\n"
                        +k+"phase="+(n==0?"HELD":"WITHDRAW")+"\n"+k+"sold=0\n"+k+"spent=0\n";
            }
            Files.writeString(file,legacy);
            List<SaleJournal.Entry> old = journal.loadAll();
            check(old.size()==2 && old.get(0).phase==SaleJournal.Phase.HELD
                    && old.get(1).phase==SaleJournal.Phase.WITHDRAW
                    && old.stream().allMatch(q -> q.slot == -1), "v0.0.3 in-progress fill migrates without losing withdrawal receipt");
            journal.saveAll(List.of()); check(journal.loadAll().isEmpty(), "clear after collection");
            Files.writeString(file, "format=bad");
            boolean corrupt = false;
            try { journal.loadAll(); } catch (java.io.IOException expected) { corrupt = true; }
            check(corrupt, "corrupt record fails closed");
            journal.release(); check(other.acquire(), "lock released after stop");
        } finally {
            journal.release(); other.release();
            Files.deleteIfExists(file); Files.deleteIfExists(dir.resolve("seller.lock")); Files.deleteIfExists(dir);
        }
        System.out.println("Bank Seller policy, journal and draft checks passed: " + assertions);
    }
}
