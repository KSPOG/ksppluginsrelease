package net.runelite.client.plugins.microbot.kspbankseller;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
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
        check(plan(normal,false,Set.of(),Set.of(),Map.of(),1,50,2000,100).quantity == 950, "noted withdrawal and reserve");
        check(plan(normal,false,Set.of(),Set.of(),Map.of(),1,0,133,100).quantity == 133, "batch limit");
        check(plan(normal,false,Set.of(),Set.of(),Map.of(),1,1000,2000,100) == null, "whole stock protected");
        check(plan(normal,false,Set.of(),Set.of(100),Map.of(),1,0,1000,100) == null, "existing GE offer");
        check(plan(normal,false,Set.of(),Set.of(),Map.of(100,1),1,0,1000,100) == null, "existing unnoted inventory");
        check(plan(normal,false,Set.of(),Set.of(),Map.of(101,1),1,0,1000,100) == null, "existing noted inventory");
        check(plan(normal,false,Set.of(),Set.of(),Map.of(),0,0,1000,100) == null, "full inventory");
        check(plan(normal,false,Set.of(),Set.of(),Map.of(),1,0,1000,0) == null, "zero quote");
        check(plan(normal,false,Set.of(),Set.of(),Map.of(),1,0,1000,Integer.MAX_VALUE).quantity == 1, "offer GP cap");
        check(plan(normal,false,Set.of(),Set.of(),Map.of(),1,0,1000,(long)Integer.MAX_VALUE+1) == null, "unsupported long price");
        check(plan(stock(100,100,1000,true,true,true,false,false,false),false,Set.of(),Set.of(),Map.of(),5,0,1000,100).quantity == 5, "unnotable nonstackable limited by spaces");
        check(plan(stock(100,100,1000,true,true,true,false,true,false),false,Set.of(),Set.of(),Map.of(),1,0,1000,100).quantity == 1000, "stackable capacity");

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
            check(journal.load() == null, "empty journal");
            SaleJournal.Entry e = new SaleJournal.Entry("Example", "Test item", 301,100,101,10,1,100,100,SaleJournal.Phase.WITHDRAW,0,0);
            journal.save(e);
            check(journal.load().phase == SaleJournal.Phase.WITHDRAW && journal.load().quantity == 10, "withdraw intent survives restart");
            journal.save(e.phase(SaleJournal.Phase.HELD));
            check(journal.load().phase == SaleJournal.Phase.HELD, "held recovery");
            journal.save(e.phase(SaleJournal.Phase.SUBMIT));
            check(journal.load().phase == SaleJournal.Phase.SUBMIT, "submit intent survives restart");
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
            journal.save(e.collect(cancelled));
            check(journal.load().phase == SaleJournal.Phase.COLLECT && journal.load().sold == 4 && journal.load().spent == 396, "actual collection receipt persisted");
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
            journal.clear(); check(journal.load() == null, "clear after collection");
            Files.writeString(file, "format=bad");
            boolean corrupt = false;
            try { journal.load(); } catch (java.io.IOException expected) { corrupt = true; }
            check(corrupt, "corrupt record fails closed");
            journal.release(); check(other.acquire(), "lock released after stop");
        } finally {
            journal.release(); other.release();
            Files.deleteIfExists(file); Files.deleteIfExists(dir.resolve("seller.lock")); Files.deleteIfExists(dir);
        }
        System.out.println("Bank Seller policy, journal and draft checks passed: " + assertions);
    }
}
